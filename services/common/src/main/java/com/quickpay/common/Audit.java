package com.quickpay.common;

import com.quickpay.common.events.EventBus;
import com.quickpay.common.events.Topics;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/** Sends an activity-log line to audit-reporting-service. */
@Component
public class Audit {
    private final EventBus bus;

    public Audit(EventBus bus) {
        this.bus = bus;
    }

    public void log(String merchantId, Principal actor, String action, String details) {
        Map<String, Object> d = new HashMap<>();
        d.put("merchantId", merchantId);
        d.put("actorEmail", actor == null ? "system" : actor.email());
        d.put("actorRole", actor == null ? "SYSTEM" : actor.role());
        d.put("action", action);
        d.put("details", details);
        bus.publish(Topics.AUDIT, "ACTIVITY", d);
    }
}
