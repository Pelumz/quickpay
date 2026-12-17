package com.quickpay.gateway;

import com.quickpay.common.Services;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.Set;

/** Edge router: /{service}/** -> that service. Blocks /internal/** so only services can call each other. */
@RestController
public class ProxyController {
    private static final Set<String> PASS = Set.of("authorization", "content-type", "accept", "x-forwarded-for", "user-agent");
    private final Services services;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(30)).build();

    public ProxyController(Services services) {
        this.services = services;
    }

    @RequestMapping("/{prefix:auth-service|identity-service|payment-gateway|settlement-service|virtual-account|payout-service|invoicing-service|dispute-service|notification-service|role-access|audit-reporting}/**")
    public ResponseEntity<byte[]> proxy(@PathVariable String prefix, HttpServletRequest req) throws IOException, InterruptedException {
        String rest = req.getRequestURI().substring(prefix.length() + 1);
        if (rest.startsWith("/internal") || rest.isEmpty()) {
            return ResponseEntity.status(404).body("{\"error\":\"Not found\"}".getBytes());
        }
        String target = services.url(Routes.PREFIX.get(prefix)) + rest + (req.getQueryString() == null ? "" : "?" + req.getQueryString());
        byte[] body = req.getInputStream().readAllBytes();
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(target)).timeout(Duration.ofSeconds(150))
                .method(req.getMethod(), body.length == 0 ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
        var names = req.getHeaderNames();
        while (names.hasMoreElements()) {
            String n = names.nextElement();
            if (PASS.contains(n.toLowerCase())) b.header(n, req.getHeader(n));
        }
        HttpResponse<byte[]> res;
        try {
            res = http.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            return ResponseEntity.status(503).header(HttpHeaders.CONTENT_TYPE, "application/json")
                    .body(("{\"error\":\"" + prefix + " is waking up or unavailable. Try again in a moment.\"}").getBytes());
        }
        HttpHeaders out = new HttpHeaders();
        res.headers().firstValue("content-type").ifPresent(v -> out.set(HttpHeaders.CONTENT_TYPE, v));
        res.headers().firstValue("content-disposition").ifPresent(v -> out.set(HttpHeaders.CONTENT_DISPOSITION, v));
        return ResponseEntity.status(res.statusCode()).headers(out).body(res.body());
    }

    static Map<String, String> routes() {
        return Routes.PREFIX;
    }
}
