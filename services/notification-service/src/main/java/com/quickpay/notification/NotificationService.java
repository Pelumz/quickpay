package com.quickpay.notification;

import com.quickpay.common.ApiException;
import com.quickpay.common.Maps;
import com.quickpay.common.events.EventHandler;
import com.quickpay.common.events.QpEvent;
import com.quickpay.common.events.Topics;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One place that sends every email, SMS and in-app message (NOTIFICATION-API-SERVICE in WayaQuick).
 * On the demo host providers run in sandbox: messages are stored and shown in the consoles, not delivered.
 */
@Slf4j
@Service
public class NotificationService implements EventHandler {
    private final MessageRepository messages;
    private final String emailProvider;
    private final String smsProvider;

    public NotificationService(MessageRepository messages,
                               @Value("${QP_EMAIL_PROVIDER:Sandbox mailbox (not delivered)}") String emailProvider,
                               @Value("${QP_SMS_PROVIDER:Sandbox SMS (not delivered)}") String smsProvider) {
        this.messages = messages;
        this.emailProvider = emailProvider;
        this.smsProvider = smsProvider;
    }

    @Override
    public Set<String> topics() {
        return Set.of(Topics.NOTIFICATION);
    }

    @Override
    @Transactional
    public void handle(QpEvent e) {
        Map<String, Object> d = e.data();
        Message m = new Message();
        m.setChannel(Maps.req(d, "channel"));
        m.setMerchantId(Maps.str(d, "merchantId"));
        m.setRecipient(Maps.req(d, "to"));
        m.setTemplate(Maps.str(d, "template"));
        m.setSubject(Maps.str(d, "subject"));
        String body = Maps.str(d, "body");
        m.setBody(body != null && body.length() > 2900 ? body.substring(0, 2900) : body);
        m.setProvider(switch (m.getChannel()) {
            case "EMAIL" -> emailProvider;
            case "SMS" -> smsProvider;
            default -> "In-app";
        });
        m.setStatus("SENT");
        m.setEventId(e.id());
        m.setCreatedAt(Instant.now());
        messages.save(m);
        log.info("[NOTIFY] {} to {} ({}) {}", m.getChannel(), m.getRecipient(), m.getTemplate(), m.getSubject());
    }

    public Map<String, Object> inbox(String merchantId) {
        return Map.of("unread", messages.countByMerchantIdAndChannelAndReadFlagFalse(merchantId, "IN_APP"),
                "items", messages.findTop100ByMerchantIdAndChannelOrderByIdDesc(merchantId, "IN_APP").stream().map(NotificationService::view).toList());
    }

    public List<Map<String, Object>> outbox(String merchantId) {
        return messages.findTop200ByMerchantIdAndChannelNotOrderByIdDesc(merchantId, "IN_APP").stream().map(NotificationService::view).toList();
    }

    @Transactional
    public void markRead(String merchantId, Long id) {
        Message m = messages.findById(id).filter(x -> merchantId.equals(x.getMerchantId()))
                .orElseThrow(() -> ApiException.notFound("Notification not found"));
        m.setReadFlag(true);
    }

    @Transactional
    public void markAllRead(String merchantId) {
        messages.findTop100ByMerchantIdAndChannelOrderByIdDesc(merchantId, "IN_APP").forEach(m -> m.setReadFlag(true));
    }

    public List<Map<String, Object>> all(String to) {
        return (to == null || to.isBlank() ? messages.findTop300ByOrderByIdDesc() : messages.findTop50ByRecipientIgnoreCaseOrderByIdDesc(to.trim()))
                .stream().map(NotificationService::view).toList();
    }

    static Map<String, Object> view(Message m) {
        Map<String, Object> v = new LinkedHashMap<>();
        v.put("id", m.getId());
        v.put("channel", m.getChannel());
        v.put("merchantId", m.getMerchantId());
        v.put("to", m.getRecipient());
        v.put("template", m.getTemplate());
        v.put("subject", m.getSubject());
        v.put("body", m.getBody());
        v.put("provider", m.getProvider());
        v.put("status", m.getStatus());
        v.put("read", m.isReadFlag());
        v.put("createdAt", m.getCreatedAt().toString());
        return v;
    }
}
