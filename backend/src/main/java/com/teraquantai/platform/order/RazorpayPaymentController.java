package com.teraquantai.platform.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;

@RestController
@RequestMapping("/api/v1")
public class RazorpayPaymentController {
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final RestClient razorpay;
    private final String keyId;
    private final String webhookSecret;
    private final int expiryMinutes;
    private final long maxTransactionPaise;
    private final boolean credentialsConfigured;

    public RazorpayPaymentController(
            JdbcTemplate jdbc,
            ObjectMapper mapper,
            @Value("${app.payments.razorpay.key-id:}") String keyId,
            @Value("${app.payments.razorpay.key-secret:}") String keySecret,
            @Value("${app.payments.razorpay.webhook-secret:}") String webhookSecret,
            @Value("${app.payments.razorpay.base-url:https://api.razorpay.com}") String baseUrl,
            @Value("${app.payments.razorpay.qr-expiry-minutes:15}") int expiryMinutes,
            @Value("${app.payments.razorpay.max-transaction-paise:4000000}") long maxTransactionPaise) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.keyId = keyId;
        this.webhookSecret = webhookSecret;
        this.expiryMinutes = Math.max(15, Math.min(expiryMinutes, 120));
        this.maxTransactionPaise = Math.min(maxTransactionPaise, 4_000_000L);
        this.credentialsConfigured = keyId != null && !keyId.isBlank() && keySecret != null && !keySecret.isBlank();
        this.razorpay = RestClient.builder()
            .baseUrl(baseUrl + "/v1")
            .defaultHeaders(h -> h.setBasicAuth(keyId, keySecret))
            .build();
    }

    @PostMapping("/orders/{orderId}/razorpay-qr")
    @Transactional
    public Map<String,Object> createQr(@PathVariable UUID orderId, java.security.Principal principal) {
        requireConfigured();
        UUID userId = jdbc.queryForObject("select id from users where email=?", UUID.class, principal.getName());
        Map<String,Object> order = jdbc.queryForMap(
            "select order_number,total_paise,status from customer_orders where id=? and user_id=?",
            orderId, userId);
        if (!"PENDING_PAYMENT".equals(order.get("status")))
            throw new IllegalArgumentException("This order is not awaiting payment.");
        jdbc.update("update payment_attempts set status='EXPIRED',updated_at=now() where order_id=? and status='ACTIVE' and expires_at<=now()", orderId);
        Long active = jdbc.queryForObject(
            "select count(*) from payment_attempts where order_id=? and status='ACTIVE' and expires_at>now()",
            Long.class, orderId);
        if (active != null && active > 0)
            return jdbc.queryForMap(
                "select provider_qr_code_id as \"qrCodeId\",qr_image_url as \"imageUrl\",qr_short_url as \"shortUrl\",expires_at as \"expiresAt\",amount_paise as \"amountPaise\" from payment_attempts where order_id=? and status='ACTIVE' and expires_at>now() order by created_at desc limit 1",
                orderId);

        long amount = ((Number) order.get("total_paise")).longValue();
        if (amount <= 0) throw new IllegalArgumentException("Order amount must be greater than zero.");
        if (amount > maxTransactionPaise) {
            throw new IllegalArgumentException("This order exceeds the configured Razorpay per-transaction limit of ₹40,000.");
        }
        long closeBy = Instant.now().plusSeconds(expiryMinutes * 60L).getEpochSecond();
        Map<String,Object> request = Map.of(
            "type", "upi_qr",
            "name", "TerraQuantAI",
            "usage", "single_use",
            "fixed_amount", true,
            "payment_amount", amount,
            "description", "Order " + order.get("order_number"),
            "close_by", closeBy,
            "notes", Map.of("terraquant_order_id", orderId.toString())
        );
        Map<?,?> response = razorpay.post().uri("/payments/qr_codes")
            .contentType(MediaType.APPLICATION_JSON).body(request)
            .retrieve().body(Map.class);
        if (response == null || response.get("id") == null)
            throw new IllegalStateException("Razorpay did not return a QR code.");
        String qrId = String.valueOf(response.get("id"));
        String imageUrl = response.get("image_url") == null ? null : String.valueOf(response.get("image_url"));
        String shortUrl = response.get("short_url") == null ? null : String.valueOf(response.get("short_url"));
        long actualCloseBy = response.get("close_by") instanceof Number n ? n.longValue() : closeBy;
        jdbc.update("""
            insert into payment_attempts(order_id,provider_qr_code_id,status,amount_paise,qr_image_url,qr_short_url,expires_at)
            values (?,?,'ACTIVE',?,?,?,to_timestamp(?))
            """, orderId, qrId, amount, imageUrl, shortUrl, actualCloseBy);
        return Map.of("qrCodeId", qrId, "imageUrl", imageUrl == null ? "" : imageUrl,
            "shortUrl", shortUrl == null ? "" : shortUrl, "expiresAt", Instant.ofEpochSecond(actualCloseBy).toString(),
            "amountPaise", amount);
    }

    @GetMapping("/orders/{orderId}/razorpay-status")
    public Map<String,Object> paymentStatus(@PathVariable UUID orderId, java.security.Principal principal) {
        UUID userId = jdbc.queryForObject("select id from users where email=?", UUID.class, principal.getName());
        Map<String,Object> order = jdbc.queryForMap(
            "select status from customer_orders where id=? and user_id=?", orderId, userId);
        var attempts = jdbc.queryForList(
            "select status,provider_qr_code_id as \"qrCodeId\",expires_at as \"expiresAt\" from payment_attempts where order_id=? order by created_at desc limit 1",
            orderId);
        return Map.of("orderStatus", order.get("status"), "payment",
            attempts.isEmpty() ? Map.of() : attempts.get(0));
    }

    @PostMapping("/payments/razorpay/webhook")
    @Transactional
    public Map<String,Object> webhook(@RequestBody String rawBody,
            @RequestHeader(value="X-Razorpay-Signature", required=false) String signature,
            @RequestHeader(value="X-Razorpay-Event-Id", required=false) String eventId) throws Exception {
        if (webhookSecret == null || webhookSecret.isBlank() || signature == null || eventId == null)
            throw new AccessDeniedException("Webhook authentication failed.");
        String expected = hmac(rawBody, webhookSecret);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8)))
            throw new AccessDeniedException("Webhook authentication failed.");

        JsonNode root = mapper.readTree(rawBody);
        String event = root.path("event").asText("");
        int inserted = jdbc.update("""
            insert into payment_webhook_events(provider_event_id,event_type,payload)
            values (?,?,cast(? as jsonb)) on conflict(provider_event_id) do nothing
            """, eventId, event, rawBody);
        if (inserted == 0) return Map.of("received", true, "duplicate", true);

        if ("qr_code.credited".equals(event)) {
            JsonNode qr = root.path("payload").path("qr_code").path("entity");
            JsonNode payment = root.path("payload").path("payment").path("entity");
            String qrId = qr.path("id").asText("");
            String paymentId = payment.path("id").asText("");
            String paymentQrId = payment.path("qr_code_id").asText("");
            long paidAmount = payment.path("amount").asLong(-1);
            String currency = payment.path("currency").asText("");
            boolean captured = payment.path("status").asText("").equals("captured")
                && payment.path("captured").asBoolean(false);
            var rows = jdbc.queryForList(
                "select id,order_id,amount_paise from payment_attempts where provider_qr_code_id=? for update", qrId);
            if (!rows.isEmpty() && captured && !paymentId.isBlank() && qrId.equals(paymentQrId) && "INR".equals(currency)) {
                Map<String,Object> attempt = rows.get(0);
                long expectedAmount = ((Number) attempt.get("amount_paise")).longValue();
                UUID orderId = (UUID) attempt.get("order_id");
                if (paidAmount == expectedAmount) {
                    int updated = jdbc.update("update payment_attempts set status='PAID',provider_payment_id=?,updated_at=now() where id=? and status<>'PAID'",
                        paymentId, attempt.get("id"));
                    if (updated == 1) {
                        jdbc.update("update customer_orders set status='PAID',updated_at=now() where id=? and status in ('PENDING_PAYMENT','EXPIRED')", orderId);
                    }
                }
            }
        } else if ("qr_code.closed".equals(event)) {
            JsonNode qr = root.path("payload").path("qr_code").path("entity");
            String qrId = qr.path("id").asText("");
            if (!qrId.isBlank()) {
                jdbc.update("update payment_attempts set status='EXPIRED',updated_at=now() "
                    + "where provider_qr_code_id=? and status='ACTIVE'", qrId);
            }
        }
        jdbc.update("update payment_webhook_events set processed_at=now() where provider_event_id=?", eventId);
        return Map.of("received", true, "duplicate", false);
    }

    private void requireConfigured() {
        if (!credentialsConfigured)
            throw new IllegalStateException("Razorpay API credentials are not fully configured in the backend environment.");
    }

    private String hmac(String body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }
}
