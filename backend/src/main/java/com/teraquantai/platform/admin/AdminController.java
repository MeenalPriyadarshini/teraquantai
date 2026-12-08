package com.teraquantai.platform.admin;

import com.teraquantai.platform.storage.PrivateFileStorage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.io.IOException;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    private final JdbcTemplate jdbc;
    private final PrivateFileStorage storage;

    public AdminController(JdbcTemplate jdbc, PrivateFileStorage storage) {
        this.jdbc = jdbc;
        this.storage = storage;
    }

    @GetMapping("/dashboard")
    public Map<String,Object> dashboard() {
        return Map.of(
            "publishedProducts", count("select count(*) from products where status='PUBLISHED'"),
            "draftProducts", count("select count(*) from products where status='DRAFT'"),
            "freeDraftProducts", count("select count(*) from products where status='DRAFT' and price_paise=0"),
            "paidDraftProducts", count("select count(*) from products where status='DRAFT' and price_paise>0"),
            "archivedProducts", count("select count(*) from products where status='ARCHIVED'"),
            "totalProducts", count("select count(*) from products"),
            "customers", count("select count(*) from users where role='CUSTOMER'"),
            "totalOrders", count("select count(*) from customer_orders"));
    }

    @GetMapping("/customers")
    public List<Map<String,Object>> customers() {
        return jdbc.queryForList(
            "select id,email,coalesce(display_name,'') as \"displayName\","
                + "email_verified as \"emailVerified\",enabled,created_at as \"createdAt\" "
                + "from users where role='CUSTOMER' order by created_at desc");
    }

    @GetMapping("/categories")
    public List<Map<String,Object>> categories() {
        return jdbc.queryForList(
            "select id,slug,name,coalesce(description,'') as description,display_order as \"displayOrder\",active "
                + "from categories order by display_order,name");
    }

    public record CategoryRequest(@NotBlank String slug, @NotBlank String name, String description, Integer displayOrder) {}

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> createCategory(@Valid @RequestBody CategoryRequest request) {
        String slug = normalizeSlug(request.slug());
        UUID id = UUID.randomUUID();
        jdbc.update("insert into categories(id,slug,name,description,display_order,active) values (?,?,?,?,?,true)",
            id, slug, request.name().trim(), blankToNull(request.description()),
            request.displayOrder() == null ? 0 : request.displayOrder());
        return category(id);
    }

    @PatchMapping("/categories/{id}")
    public Map<String,Object> updateCategory(@PathVariable UUID id, @RequestBody Map<String,Object> body) {
        if (body.containsKey("name")) {
            String name = String.valueOf(body.get("name")).trim();
            if (name.isBlank()) throw new IllegalArgumentException("Category name is required.");
            jdbc.update("update categories set name=? where id=?", name, id);
        }
        if (body.containsKey("description"))
            jdbc.update("update categories set description=? where id=?", blankToNull((String) body.get("description")), id);
        if (body.containsKey("displayOrder"))
            jdbc.update("update categories set display_order=? where id=?", ((Number) body.get("displayOrder")).intValue(), id);
        if (body.containsKey("active")) {
            boolean active = Boolean.TRUE.equals(body.get("active"));
            if (!active) {
                Long published = jdbc.queryForObject(
                    "select count(*) from products where category_id=? and status='PUBLISHED'", Long.class, id);
                if (published != null && published > 0)
                    throw new IllegalArgumentException("Unpublish or archive this category's products before deactivating it.");
            }
            jdbc.update("update categories set active=? where id=?", active, id);
        }
        return category(id);
    }

    @GetMapping("/products")
    public List<Map<String,Object>> products(@RequestParam(required=false) String status,
            @RequestParam(required=false) String pricing,
            @RequestParam(required=false) String search) {
        String normalizedStatus = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        String normalizedPricing = pricing == null || pricing.isBlank() ? null : pricing.trim().toUpperCase();
        if (normalizedPricing != null && !List.of("FREE","PAID").contains(normalizedPricing))
            throw new IllegalArgumentException("Unknown product pricing filter.");
        if (normalizedStatus != null && !List.of("DRAFT","PUBLISHED","ARCHIVED").contains(normalizedStatus))
            throw new IllegalArgumentException("Unknown product status.");
        String term = search == null || search.isBlank() ? null : "%" + search.trim().toLowerCase() + "%";
        return jdbc.queryForList(
            "select p.id,p.slug,p.title,p.category_id as \"categoryId\",c.slug as \"categorySlug\",c.name as \"categoryName\","
                + "p.summary,p.market,p.forecast_start_date as \"forecastStartDate\",p.forecast_end_date as \"forecastEndDate\","
                + "p.frequency,p.price_paise as \"pricePaise\",p.currency,p.file_format as format,p.status,"
                + "p.published_at as \"publishedAt\","
                + "(select count(*) from product_versions v where v.product_id=p.id) as \"versionCount\","
                + "(select max(version_number) from product_versions v where v.product_id=p.id) as \"latestVersion\","
                + "(select original_filename from product_versions v where v.product_id=p.id order by version_number desc limit 1) as \"latestFilename\","
                + "(select file_size_bytes from product_versions v where v.product_id=p.id order by version_number desc limit 1) as \"latestFileSizeBytes\" "
                + "from products p join categories c on c.id=p.category_id "
                + "where (cast(? as text) is null or p.status=?) "
                + "and (cast(? as text) is null or (?='FREE' and p.price_paise=0) or (?='PAID' and p.price_paise>0)) "
                + "and (cast(? as text) is null or lower(p.title || ' ' || p.slug) like ?) "
                + "order by p.updated_at desc",
            normalizedStatus, normalizedStatus, normalizedPricing, normalizedPricing, normalizedPricing, term, term);
    }

    public record ProductRequest(
        @NotBlank String title, @NotBlank String slug, @NotBlank String categorySlug,
        @NotBlank String summary, String market, LocalDate forecastStartDate,
        LocalDate forecastEndDate, String frequency, Long pricePaise, String format) {}

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Map<String,Object> createProduct(@Valid @RequestBody ProductRequest request) {
        validateProduct(request);
        UUID categoryId = jdbc.queryForObject("select id from categories where slug=? and active=true",
            UUID.class, request.categorySlug().trim());
        UUID id = UUID.randomUUID();
        jdbc.update(
            "insert into products(id,slug,title,category_id,summary,market,forecast_start_date,forecast_end_date,frequency,price_paise,currency,file_format,status) "
                + "values (?,?,?,?,?,?,?,?,?,?,'INR',?,'DRAFT')",
            id, normalizeSlug(request.slug()), request.title().trim(), categoryId, request.summary().trim(),
            blankToNull(request.market()), request.forecastStartDate(), request.forecastEndDate(),
            blankToNull(request.frequency()), request.pricePaise(), normalizeFormat(request.format()));
        return product(id);
    }

    @PatchMapping("/products/{id}")
    @Transactional
    public Map<String,Object> updateProduct(@PathVariable UUID id, @Valid @RequestBody ProductRequest request) {
        product(id);
        validateProduct(request);
        UUID categoryId = jdbc.queryForObject("select id from categories where slug=? and active=true",
            UUID.class, request.categorySlug().trim());
        jdbc.update(
            "update products set slug=?,title=?,category_id=?,summary=?,market=?,forecast_start_date=?,forecast_end_date=?,frequency=?,price_paise=?,file_format=?,updated_at=now() where id=?",
            normalizeSlug(request.slug()), request.title().trim(), categoryId, request.summary().trim(),
            blankToNull(request.market()), request.forecastStartDate(), request.forecastEndDate(),
            blankToNull(request.frequency()), request.pricePaise(), normalizeFormat(request.format()), id);
        return product(id);
    }

    @PostMapping("/products/{id}/files")
    @Transactional
    public Map<String,Object> uploadInitialFile(@PathVariable UUID id, @RequestParam("file") MultipartFile file,
            @RequestParam(required=false) String changeSummary, Principal principal) throws IOException {
        product(id);
        Long versions = jdbc.queryForObject("select count(*) from product_versions where product_id=?", Long.class, id);
        if (versions != null && versions > 0)
            throw new IllegalArgumentException("This product already has a report. Use the add-version action for corrections.");
        return storeVersion(id, file, false, changeSummary, principal);
    }

    @PostMapping("/products/{id}/versions")
    @Transactional
    public Map<String,Object> addVersion(@PathVariable UUID id, @RequestParam("file") MultipartFile file,
            @RequestParam(required=false) String changeSummary, Principal principal) throws IOException {
        product(id);
        return storeVersion(id, file, true, changeSummary, principal);
    }

    private Map<String,Object> storeVersion(UUID productId, MultipartFile file, boolean correction,
            String changeSummary, Principal principal) throws IOException {
        String key = storage.store(file);
        String original = file.getOriginalFilename() == null ? "report" : file.getOriginalFilename();
        String format = original.substring(original.lastIndexOf('.') + 1).toUpperCase();
        if ("PPTX".equals(format)) format = "PPT";
        Integer next = jdbc.queryForObject(
            "select coalesce(max(version_number),0)+1 from product_versions where product_id=?",
            Integer.class, productId);
        UUID userId = jdbc.queryForObject("select id from users where email=?", UUID.class, principal.getName());
        String sha = sha256(file.getBytes());
        jdbc.update(
            "insert into product_versions(product_id,version_number,storage_key,file_format,original_filename,file_size_bytes,sha256,is_correction,change_summary,created_by) "
                + "values (?,?,?,?,?,?,?,?,?,?)",
            productId, next, key, format, safeFilename(original), file.getSize(), sha, correction,
            blankToNull(changeSummary), userId);
        jdbc.update("update products set file_format=?,updated_at=now() where id=?", format, productId);
        return Map.of("product", product(productId), "versionNumber", next, "format", format,
            "originalFilename", safeFilename(original), "fileSizeBytes", file.getSize());
    }

    @PostMapping("/products/{id}/publish")
    @Transactional
    public Map<String,Object> publish(@PathVariable UUID id) {
        Map<String,Object> item = product(id);
        Long versionCount = jdbc.queryForObject("select count(*) from product_versions where product_id=?", Long.class, id);
        if (versionCount == null || versionCount == 0)
            throw new IllegalArgumentException("Upload a report file before publishing this product.");
        Object price = item.get("pricePaise");
        if (!(price instanceof Number) || ((Number) price).longValue() < 0)
            throw new IllegalArgumentException("Set a price of zero for a free report or a positive price for a paid report.");
        jdbc.update("update products set status='PUBLISHED',published_at=coalesce(published_at,now()),updated_at=now() where id=?", id);
        return product(id);
    }

    @PostMapping("/products/{id}/unpublish")
    public Map<String,Object> unpublish(@PathVariable UUID id) {
        product(id);
        jdbc.update("update products set status='DRAFT',published_at=null,updated_at=now() where id=?", id);
        return product(id);
    }

    @PostMapping("/products/{id}/archive")
    public Map<String,Object> archive(@PathVariable UUID id) {
        product(id);
        jdbc.update("update products set status='ARCHIVED',updated_at=now() where id=?", id);
        return product(id);
    }

    @PostMapping("/products/{id}/restore")
    @Transactional
    public Map<String,Object> restore(@PathVariable UUID id) {
        product(id);
        jdbc.update("update products set status='DRAFT',published_at=null,updated_at=now() where id=? and status='ARCHIVED'", id);
        return product(id);
    }

    @DeleteMapping("/products/{id}")
    @Transactional
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProduct(@PathVariable UUID id) {
        product(id);
        Long orders = jdbc.queryForObject("select count(*) from order_items where product_id=?", Long.class, id);
        if (orders != null && orders > 0)
            throw new IllegalArgumentException("This product has customer order history and cannot be permanently deleted. Archive it instead.");
        List<String> keys = jdbc.queryForList(
            "select storage_key from product_versions where product_id=?", String.class, id);
        jdbc.update("delete from product_versions where product_id=?", id);
        jdbc.update("delete from products where id=?", id);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() {
                    for (String key : keys) {
                        try { storage.delete(key); }
                        catch (IOException ex) { /* Keep database deletion committed; orphan cleanup can retry safely. */ }
                    }
                }
            });
        }
    }

    @GetMapping("/products/{id}/versions")
    public List<Map<String,Object>> versions(@PathVariable UUID id) {
        product(id);
        return jdbc.queryForList(
            "select version_number as \"versionNumber\",file_format as format,original_filename as \"originalFilename\","
                + "file_size_bytes as \"fileSizeBytes\",is_correction as \"isCorrection\","
                + "change_summary as \"changeSummary\",created_at as \"createdAt\" "
                + "from product_versions where product_id=? order by version_number desc", id);
    }

    private Map<String,Object> product(UUID id) {
        return jdbc.queryForMap(
            "select p.id,p.slug,p.title,p.category_id as \"categoryId\",c.slug as \"categorySlug\",c.name as \"categoryName\","
                + "p.summary,p.market,p.forecast_start_date as \"forecastStartDate\",p.forecast_end_date as \"forecastEndDate\","
                + "p.frequency,p.price_paise as \"pricePaise\",p.currency,p.file_format as format,p.status,"
                + "p.published_at as \"publishedAt\",(select count(*) from product_versions v where v.product_id=p.id) as \"versionCount\" "
                + "from products p join categories c on c.id=p.category_id where p.id=?", id);
    }

    private Map<String,Object> category(UUID id) {
        return jdbc.queryForMap(
            "select id,slug,name,coalesce(description,'') as description,display_order as \"displayOrder\",active from categories where id=?", id);
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }

    private void validateProduct(ProductRequest request) {
        if (request == null) throw new IllegalArgumentException("Product details are required.");
        if (request.title() == null || request.title().isBlank()) throw new IllegalArgumentException("Product title is required.");
        if (request.summary() == null || request.summary().isBlank()) throw new IllegalArgumentException("Product summary is required.");
        if (request.categorySlug() == null || request.categorySlug().isBlank()) throw new IllegalArgumentException("Choose a product category.");
        if (request.pricePaise() != null && request.pricePaise() < 0)
            throw new IllegalArgumentException("Price cannot be negative.");
        if (request.forecastStartDate() != null && request.forecastEndDate() != null
                && request.forecastEndDate().isBefore(request.forecastStartDate()))
            throw new IllegalArgumentException("Forecast end date must be on or after the start date.");
        normalizeFormat(request.format());
        normalizeSlug(request.slug());
    }

    private String normalizeFormat(String value) {
        String format = value == null ? "" : value.trim().toUpperCase();
        if (!List.of("PDF","PPT").contains(format)) throw new IllegalArgumentException("Report format must be PDF or PPT.");
        return format;
    }

    private String normalizeSlug(String value) {
        String slug = value == null ? "" : value.trim().toLowerCase();
        if (!slug.matches("[a-z0-9]+(?:-[a-z0-9]+)*"))
            throw new IllegalArgumentException("Slug may contain lowercase letters, numbers and single hyphens only.");
        return slug;
    }

    private String blankToNull(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    private String safeFilename(String value) {
        String name = value.replaceAll("[\\\\/\\r\\n\\t]", "_").trim();
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private String sha256(byte[] bytes) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes);
            return java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }
}
