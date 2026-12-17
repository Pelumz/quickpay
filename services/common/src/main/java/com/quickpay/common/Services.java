package com.quickpay.common;

import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** Where each QuickPay microservice lives. Override with QP_URL_<NAME> (e.g. QP_URL_SETTLEMENT). */
@Component
public class Services {
    public static final Map<String, Integer> LOCAL_PORTS = new LinkedHashMap<>();

    static {
        LOCAL_PORTS.put("gateway", 8080);
        LOCAL_PORTS.put("auth", 8101);
        LOCAL_PORTS.put("identity", 8102);
        LOCAL_PORTS.put("payment", 8103);
        LOCAL_PORTS.put("settlement", 8104);
        LOCAL_PORTS.put("va", 8105);
        LOCAL_PORTS.put("payout", 8106);
        LOCAL_PORTS.put("invoicing", 8107);
        LOCAL_PORTS.put("dispute", 8108);
        LOCAL_PORTS.put("notification", 8109);
        LOCAL_PORTS.put("role", 8110);
        LOCAL_PORTS.put("audit", 8111);
    }

    public static final Map<String, String> DISPLAY = Map.ofEntries(
            Map.entry("gateway", "api-gateway"), Map.entry("auth", "auth-service"),
            Map.entry("identity", "identity-service"), Map.entry("payment", "payment-gateway-service"),
            Map.entry("settlement", "settlement-service"), Map.entry("va", "virtual-account-service"),
            Map.entry("payout", "payout-service"), Map.entry("invoicing", "invoicing-service"),
            Map.entry("dispute", "dispute-service"), Map.entry("notification", "notification-service"),
            Map.entry("role", "role-access-service"), Map.entry("audit", "audit-reporting-service"));

    private final Environment env;

    public Services(Environment env) {
        this.env = env;
    }

    public String url(String name) {
        String v = env.getProperty("QP_URL_" + name.toUpperCase());
        if (v != null && !v.isBlank()) return v.replaceAll("/$", "");
        Integer port = LOCAL_PORTS.get(name);
        if (port == null) throw new IllegalArgumentException("Unknown service " + name);
        return "http://localhost:" + port;
    }

    public String publicUrl(String key, String fallback) {
        String v = env.getProperty(key);
        return v == null || v.isBlank() ? fallback : v.replaceAll("/$", "");
    }
}
