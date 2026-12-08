package com.teraquantai.platform.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import com.teraquantai.platform.storage.PrivateFileStorage;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.beans.factory.annotation.Value;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {
    private final JdbcTemplate jdbc;
    private final long maxTransactionPaise;
    private final PrivateFileStorage storage;

    public OrderController(JdbcTemplate jdbc,
            @Value("${app.payments.razorpay.max-transaction-paise:4000000}") long maxTransactionPaise,
            PrivateFileStorage storage) {
        this.jdbc = jdbc;
        this.maxTransactionPaise = Math.min(maxTransactionPaise, 4_000_000L);
        this.storage = storage;
    }

    public record CreateOrderRequest(@NotEmpty List<@NotNull UUID> productIds) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String,Object> create(@Valid @RequestBody CreateOrderRequest request, Principal principal) {
        List<UUID> ids = request.productIds().stream().distinct().toList();
        if (ids.size() != request.productIds().size()) throw new IllegalArgumentException("Duplicate products are not allowed.");
        if (ids.isEmpty()) throw new IllegalArgumentException("Your cart is empty.");

        List<Map<String,Object>> products = new ArrayList<>();
        for (UUID id : ids) {
            List<Map<String,Object>> found = jdbc.queryForList(
                "select p.id,p.title,p.price_paise,(select v.id from product_versions v where v.product_id=p.id order by v.version_number desc limit 1) as product_version_id from products p where p.id=? and p.status='PUBLISHED'", id);
            if (found.isEmpty()) throw new IllegalArgumentException("One or more reports are no longer available.");
            if (found.get(0).get("product_version_id") == null)
                throw new IllegalArgumentException("A report in your cart is not available for purchase yet.");
            Object listedPrice = found.get(0).get("price_paise");
            if (listedPrice instanceof Number amount && amount.longValue() == 0)
                throw new IllegalArgumentException("Free reports are accessed directly from their product page and cannot be checked out.");
            products.add(found.get(0));
        }

        long total = 0;
        for (Map<String,Object> product : products) {
            Object price = product.get("price_paise");
            if (!(price instanceof Number)) throw new IllegalArgumentException("A report in your cart has no published price yet.");
            total = Math.addExact(total, ((Number) price).longValue());
        }

        if (total > maxTransactionPaise) {
            throw new IllegalArgumentException("The order total exceeds the current per-transaction payment limit of ₹40,000. Please reduce the items in your cart.");
        }

        UUID orderId = UUID.randomUUID();
        String orderNumber = "TQ-" + orderId.toString().substring(0, 8).toUpperCase();
        UUID userId = jdbc.queryForObject("select id from users where email=?", UUID.class, principal.getName());
        jdbc.update("insert into customer_orders(id,order_number,user_id,total_paise) values (?,?,?,?)", orderId, orderNumber, userId, total);
        for (Map<String,Object> product : products) {
            jdbc.update("insert into order_items(order_id,product_id,product_title_snapshot,unit_price_paise,product_version_id) values (?,?,?,?,?)",
                orderId, product.get("id"), product.get("title"), ((Number)product.get("price_paise")).longValue(), product.get("product_version_id"));
        }
        return getOrder(orderId, userId);
    }

    @GetMapping("/me")
    public Map<String,Object> mine(Principal principal,
            @RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="10") int size) {
        UUID userId = jdbc.queryForObject("select id from users where email=?", UUID.class, principal.getName());
        int safePage = Math.max(0, page), safeSize = Math.min(50, Math.max(1, size));
        Long total = jdbc.queryForObject("select count(*) from customer_orders where user_id=?", Long.class, userId);
        List<Map<String,Object>> content = jdbc.queryForList(
            "select id,order_number as \"orderNumber\",status,total_paise as \"totalPaise\",currency,created_at as \"createdAt\" from customer_orders where user_id=? order by created_at desc limit ? offset ?",
            userId, safeSize, safePage * safeSize);
        for (Map<String,Object> order : content) {
            UUID id = (UUID) order.get("id");
            order.put("items", jdbc.queryForList("select product_id as \"productId\",product_title_snapshot as title,unit_price_paise as \"pricePaise\", 'INR' as currency from order_items where order_id=?", id));
        }
        long count = total == null ? 0 : total;
        return Map.of("content", content, "page", safePage, "size", safeSize,
            "totalElements", count, "totalPages", (int)Math.ceil((double)count / safeSize));
    }

    @GetMapping("/me/{orderId}")
    public Map<String,Object> one(@PathVariable UUID orderId, Principal principal) {
        UUID userId = jdbc.queryForObject("select id from users where email=?", UUID.class, principal.getName());
        return getOrder(orderId, userId);
    }


    @GetMapping("/me/{orderId}/items/{itemId}/download")
    public ResponseEntity<byte[]> download(@PathVariable UUID orderId, @PathVariable UUID itemId,
            Principal principal, HttpServletRequest request) throws java.io.IOException {
        UUID userId = jdbc.queryForObject("select id from users where email=?", UUID.class, principal.getName());
        Map<String,Object> file = jdbc.queryForMap("""
            select v.storage_key, v.original_filename, v.file_format
            from customer_orders o
            join order_items oi on oi.order_id=o.id
            join product_versions v on v.id=oi.product_version_id
            where o.id=? and o.user_id=? and o.status='PAID' and oi.id=?
            """, orderId, userId, itemId);
        String key = String.valueOf(file.get("storage_key"));
        byte[] bytes = storage.read(key);
        String filename = String.valueOf(file.get("original_filename"))
            .replaceAll("[\\\\/\\r\\n\\t\\\"]", "_");
        MediaType type = "PDF".equals(file.get("file_format"))
            ? MediaType.APPLICATION_PDF : MediaType.APPLICATION_OCTET_STREAM;
        jdbc.update("insert into download_logs(user_id,order_item_id,ip_address) values (?,?,cast(? as inet))",
            userId, itemId, request.getRemoteAddr());
        return ResponseEntity.ok()
            .contentType(type)
            .contentLength(bytes.length)
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
            .header(HttpHeaders.CACHE_CONTROL, "private, no-store, max-age=0")
            .header("X-Content-Type-Options", "nosniff")
            .body(bytes);
    }

    private Map<String,Object> getOrder(UUID orderId, UUID userId) {
        Map<String,Object> order = jdbc.queryForMap(
            "select id,order_number as \"orderNumber\",status,total_paise as \"totalPaise\",currency,created_at as \"createdAt\" from customer_orders where id=? and user_id=?",
            orderId, userId);
        order.put("items", jdbc.queryForList("select product_id as \"productId\",product_title_snapshot as title,unit_price_paise as \"pricePaise\",'INR' as currency from order_items where order_id=?", orderId));
        return order;
    }
}
