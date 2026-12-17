package com.quickpay.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quickpay.common.ApiException;
import com.quickpay.common.ServiceClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Sends signed webhooks to the merchant's server (x-quickpay-signature = HMAC-SHA512 of the body). */
@Slf4j
@Component
public class Webhooks {
    private final WebhookDeliveryRepository deliveries;
    private final ServiceClient client;
    private final ObjectMapper mapper = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    public Webhooks(WebhookDeliveryRepository deliveries, ServiceClient client) {
        this.deliveries = deliveries;
        this.client = client;
    }

    public void send(String merchantId, String reference, String event, Map<String, Object> data) {
        CompletableFuture.runAsync(() -> {
            try {
                Map<String, Object> m = client.get("identity", "/internal/merchants/" + merchantId);
                String url = (String) m.get("webhookUrl");
                if (url == null || url.isBlank()) return;
                String body = mapper.writeValueAsString(Map.of("event", event, "data", data));
                WebhookDelivery d = new WebhookDelivery();
                d.setMerchantId(merchantId);
                d.setReference(reference);
                d.setEvent(event);
                d.setUrl(url);
                d.setPayload(body);
                d.setSignature(sign(body, (String) m.get("webhookSecret")));
                d.setCreatedAt(Instant.now());
                deliveries.save(d);
                attempt(d);
            } catch (Exception e) {
                log.warn("webhook build failed for {}: {}", reference, e.getMessage());
            }
        });
    }

    public WebhookDelivery retry(String merchantId, Long id) {
        WebhookDelivery d = deliveries.findById(id).filter(x -> x.getMerchantId().equals(merchantId))
                .orElseThrow(() -> ApiException.notFound("Delivery not found"));
        attempt(d);
        return d;
    }

    public List<WebhookDelivery> list(String merchantId) {
        return deliveries.findTop50ByMerchantIdOrderByIdDesc(merchantId);
    }

    private void attempt(WebhookDelivery d) {
        d.setAttempts(d.getAttempts() + 1);
        d.setLastAttemptAt(Instant.now());
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(d.getUrl())).timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .header("x-quickpay-signature", d.getSignature())
                    .POST(HttpRequest.BodyPublishers.ofString(d.getPayload())).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            d.setStatusCode(res.statusCode());
            d.setSuccess(res.statusCode() >= 200 && res.statusCode() < 300);
            d.setError(d.isSuccess() ? null : "HTTP " + res.statusCode());
        } catch (Exception e) {
            d.setSuccess(false);
            d.setError(String.valueOf(e.getMessage()));
        }
        deliveries.save(d);
    }

    static String sign(String body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA512");
        mac.init(new SecretKeySpec((secret == null ? "" : secret).getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
        return HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }
}
