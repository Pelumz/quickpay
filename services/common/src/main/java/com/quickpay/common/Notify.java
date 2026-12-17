package com.quickpay.common;

import com.quickpay.common.events.EventBus;
import com.quickpay.common.events.Topics;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/** Asks notification-service to send an email / SMS / in-app message. */
@Component
public class Notify {
    private final EventBus bus;

    public Notify(EventBus bus) {
        this.bus = bus;
    }

    public void email(String merchantId, String to, String template, String subject, String body) {
        send("EMAIL", merchantId, to, template, subject, body);
    }

    public void sms(String merchantId, String to, String template, String body) {
        send("SMS", merchantId, to, template, null, body);
    }

    public void inApp(String merchantId, String template, String subject, String body) {
        send("IN_APP", merchantId, merchantId, template, subject, body);
    }

    private void send(String channel, String merchantId, String to, String template, String subject, String body) {
        if (to == null || to.isBlank()) return;
        Map<String, Object> d = new HashMap<>();
        d.put("channel", channel);
        d.put("merchantId", merchantId);
        d.put("to", to);
        d.put("template", template);
        d.put("subject", subject);
        d.put("body", body);
        bus.publish(Topics.NOTIFICATION, "SEND_" + channel, d);
    }
}
