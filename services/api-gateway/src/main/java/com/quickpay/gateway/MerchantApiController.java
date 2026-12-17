package com.quickpay.gateway;

import com.quickpay.common.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;

/**
 * Public API for merchants' own servers (WAYAQUICK-MERCHANT-INTEGRATION-MIDDLEWARE in WayaQuick).
 * Authorization: Bearer sk_test_... / sk_live_...  - checked by identity-service, IP allowlist enforced here.
 */
@RestController
@RequestMapping("/merchant-api/v1")
public class MerchantApiController {
    private final ServiceClient client;
    private final ApiCallRepository calls;

    public MerchantApiController(ServiceClient client, ApiCallRepository calls) {
        this.client = client;
        this.calls = calls;
    }

    @PostMapping("/transactions/initialize")
    public ResponseEntity<Map<String, Object>> init(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        return run(r, k -> {
            Map<String, Object> req = new HashMap<>(b);
            req.put("merchantId", k.get("merchantId"));
            req.put("mode", k.get("mode"));
            return client.post("payment", "/internal/transactions/initialize", req);
        });
    }

    @GetMapping("/transactions/verify/{reference}")
    public ResponseEntity<Map<String, Object>> verify(HttpServletRequest r, @PathVariable String reference) {
        return run(r, k -> client.get("payment", "/internal/transactions/" + reference + "?merchantId=" + k.get("merchantId")));
    }

    @GetMapping("/transactions")
    public ResponseEntity<Map<String, Object>> list(HttpServletRequest r) {
        return run(r, k -> Map.of("data", client.getList("payment", "/internal/transactions?merchantId=" + k.get("merchantId"))));
    }

    @PostMapping("/refunds")
    public ResponseEntity<Map<String, Object>> refund(HttpServletRequest r, @RequestBody Map<String, Object> b) {
        return run(r, k -> {
            String ref = Maps.req(b, "reference");
            client.get("payment", "/internal/transactions/" + ref + "?merchantId=" + k.get("merchantId"));
            return client.post("payment", "/internal/transactions/" + ref + "/refund", b);
        });
    }

    @GetMapping("/balance")
    public ResponseEntity<Map<String, Object>> balance(HttpServletRequest r) {
        return run(r, k -> client.get("va", "/internal/wallets/" + k.get("merchantId")));
    }

    @GetMapping("/logs")
    public List<Map<String, Object>> logs(HttpServletRequest r) {
        String mid = Auth.merchantId(r);
        return calls.findTop100ByMerchantIdOrderByIdDesc(mid).stream().map(c -> {
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("method", c.getMethod());
            v.put("path", c.getPath());
            v.put("mode", c.getMode());
            v.put("ip", c.getIp());
            v.put("status", c.getStatus());
            v.put("durationMs", c.getDurationMs());
            v.put("error", c.getError());
            v.put("createdAt", c.getCreatedAt().toString());
            return v;
        }).toList();
    }

    private ResponseEntity<Map<String, Object>> run(HttpServletRequest r, Function<Map<String, Object>, Map<String, Object>> fn) {
        long t = System.currentTimeMillis();
        ApiCall log = new ApiCall();
        log.setMethod(r.getMethod());
        log.setPath(r.getRequestURI());
        log.setIp(clientIp(r));
        log.setCreatedAt(Instant.now());
        int status = 200;
        Map<String, Object> body;
        try {
            String h = Optional.ofNullable(r.getHeader("Authorization")).orElse("");
            if (!h.startsWith("Bearer sk_")) throw ApiException.unauthorized("Use your secret key: Authorization: Bearer sk_...");
            Map<String, Object> k = client.post("identity", "/internal/keys/verify", Map.of("key", h.substring(7)));
            log.setMerchantId((String) k.get("merchantId"));
            log.setMode((String) k.get("mode"));
            @SuppressWarnings("unchecked")
            List<String> ips = (List<String>) k.get("ipAllowlist");
            if ("LIVE".equals(k.get("mode")) && ips != null && !ips.isEmpty() && !ips.contains(log.getIp()))
                throw ApiException.forbidden("IP " + log.getIp() + " is not on your allowlist");
            body = new LinkedHashMap<>();
            body.put("status", true);
            body.put("data", fn.apply(k));
        } catch (ApiException e) {
            status = e.getStatus().value();
            body = Map.of("status", false, "message", e.getMessage());
        } catch (RestClientResponseException e) {
            status = e.getStatusCode().value();
            body = Map.of("status", false, "message", ServiceClient.errorMessage(e));
        }
        log.setStatus(status);
        log.setDurationMs(System.currentTimeMillis() - t);
        if (status >= 400) log.setError(String.valueOf(body.get("message")));
        if (log.getMerchantId() != null) calls.save(log);
        return ResponseEntity.status(status).body(body);
    }

    static String clientIp(HttpServletRequest r) {
        String f = r.getHeader("X-Forwarded-For");
        if (f != null && !f.isBlank()) return f.split(",")[0].trim();
        return r.getRemoteAddr();
    }
}
