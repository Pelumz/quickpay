package com.quickpay.gateway;

import com.quickpay.common.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Health of every service and a merged view of recent events (the "Kafka" stream) for the admin console. */
@RestController
public class SystemController {
    private final Services services;
    private final ServiceClient client;

    public SystemController(Services services, ServiceClient client) {
        this.services = services;
        this.client = client;
    }

    @GetMapping("/system/health")
    public Map<String, Object> health() {
        Map<String, CompletableFuture<Map<String, Object>>> calls = new LinkedHashMap<>();
        for (String s : Services.LOCAL_PORTS.keySet()) {
            if ("gateway".equals(s)) continue;
            calls.put(s, CompletableFuture.supplyAsync(() -> {
                long t = System.currentTimeMillis();
                try {
                    Map<String, Object> h = client.get(s, "/health");
                    Map<String, Object> v = new LinkedHashMap<>(h);
                    v.put("latencyMs", System.currentTimeMillis() - t);
                    return v;
                } catch (Exception e) {
                    return Map.of("service", Services.DISPLAY.get(s), "status", "DOWN", "error", String.valueOf(e.getMessage()));
                }
            }));
        }
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(Map.of("service", "api-gateway", "status", "UP", "db", "UP", "latencyMs", 0));
        calls.forEach((k, f) -> {
            Map<String, Object> v = new LinkedHashMap<>(f.join());
            v.put("key", k);
            v.put("url", services.url(k));
            list.add(v);
        });
        long up = list.stream().filter(x -> "UP".equals(x.get("status"))).count();
        return Map.of("checkedAt", Instant.now().toString(), "up", up, "total", list.size(), "services", list);
    }

    @GetMapping("/system/events")
    @SuppressWarnings("unchecked")
    public Map<String, Object> events(HttpServletRequest r) {
        Auth.admin(r);
        List<Map<String, Object>> out = new ArrayList<>();
        List<CompletableFuture<Map<String, Object>>> fs = new ArrayList<>();
        for (String s : Services.LOCAL_PORTS.keySet()) {
            if ("gateway".equals(s)) continue;
            fs.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return client.get(s, "/internal/events/recent?limit=40");
                } catch (Exception e) {
                    return Map.of();
                }
            }));
        }
        for (var f : fs) {
            Map<String, Object> m = f.join();
            for (Map<String, Object> e : (List<Map<String, Object>>) m.getOrDefault("outbox", List.of())) {
                Map<String, Object> v = new LinkedHashMap<>(e);
                v.put("publisher", m.get("service"));
                out.add(v);
            }
        }
        out.sort(Comparator.comparing((Map<String, Object> e) -> String.valueOf(e.get("createdAt"))).reversed());
        return Map.of("events", out.size() > 150 ? out.subList(0, 150) : out, "topics", com.quickpay.common.events.Topics.SUBSCRIBERS);
    }
}
