package com.quickpay.gateway;

import java.util.LinkedHashMap;
import java.util.Map;

/** Public path prefix -> service. Same shape as services.wayapay.ng/<service>/... in WayaQuick. */
final class Routes {
    static final Map<String, String> PREFIX = new LinkedHashMap<>();

    static {
        PREFIX.put("auth-service", "auth");
        PREFIX.put("identity-service", "identity");
        PREFIX.put("payment-gateway", "payment");
        PREFIX.put("settlement-service", "settlement");
        PREFIX.put("virtual-account", "va");
        PREFIX.put("payout-service", "payout");
        PREFIX.put("invoicing-service", "invoicing");
        PREFIX.put("dispute-service", "dispute");
        PREFIX.put("notification-service", "notification");
        PREFIX.put("role-access", "role");
        PREFIX.put("audit-reporting", "audit");
    }

    private Routes() {
    }
}
