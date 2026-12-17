package com.quickpay.common.events;

import java.util.List;
import java.util.Map;

/** Event topics and who listens to them. Same topic names WayaQuick uses on Kafka. */
public final class Topics {
    public static final String SETTLEMENT = "quickpay.settlement";
    public static final String PAYMENT_GATEWAY = "payment.gateway";
    public static final String NOTIFICATION = "notification";
    public static final String AUDIT = "quickpay.audit";
    public static final String INVOICE = "invoice.events";
    public static final String MERCHANT = "merchant.events";
    public static final String DISPUTE = "dispute.events";

    public static final Map<String, List<String>> SUBSCRIBERS = Map.of(
            SETTLEMENT, List.of("settlement"),
            PAYMENT_GATEWAY, List.of("payment"),
            NOTIFICATION, List.of("notification"),
            AUDIT, List.of("audit"),
            INVOICE, List.of("invoicing"),
            MERCHANT, List.of("role", "va"),
            DISPUTE, List.of("payment"));

    private Topics() {
    }
}
