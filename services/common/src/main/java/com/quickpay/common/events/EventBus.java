package com.quickpay.common.events;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quickpay.common.Services;
import com.quickpay.common.ServiceClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Transactional outbox + HTTP delivery. Stands in for Kafka on the free host: the event is saved in the
 * same DB transaction as the business change, sent after commit, and retried until every listener says OK.
 * Listeners de-duplicate by event id, so delivery is at-least-once like Kafka.
 */
@Slf4j
@Component
public class EventBus {
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};
    private final OutboxEventRepository outbox;
    private final ServiceClient client;
    private final Services services;
    private final String source;
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    private final ExecutorService pool = Executors.newFixedThreadPool(4);

    public EventBus(OutboxEventRepository outbox, ServiceClient client, Services services,
                    @Value("${qp.service-name}") String source) {
        this.outbox = outbox;
        this.client = client;
        this.services = services;
        this.source = source;
    }

    public String publish(String topic, String type, Map<String, Object> data) {
        OutboxEvent e = new OutboxEvent();
        e.setId(UUID.randomUUID().toString());
        e.setTopic(topic);
        e.setType(type);
        e.setSource(source);
        e.setStatus("PENDING");
        e.setCreatedAt(Instant.now());
        try {
            e.setPayload(mapper.writeValueAsString(data));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
        outbox.save(e);
        String id = e.getId();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    pool.submit(() -> deliver(id));
                }
            });
        } else {
            pool.submit(() -> deliver(id));
        }
        log.info("[EVENT OUT] {} {} id={}", topic, type, id);
        return id;
    }

    private void deliver(String id) {
        OutboxEvent e = outbox.findById(id).orElse(null);
        if (e == null || "DELIVERED".equals(e.getStatus())) return;
        List<String> subs = Topics.SUBSCRIBERS.getOrDefault(e.getTopic(), List.of());
        e.setAttempts(e.getAttempts() + 1);
        try {
            Map<String, Object> data = mapper.readValue(e.getPayload(), MAP);
            QpEvent body = new QpEvent(e.getId(), e.getTopic(), e.getType(), e.getSource(), data, e.getCreatedAt().toString());
            for (String s : subs) {
                client.postRaw(services.url(s) + "/internal/events", body);
            }
            e.setStatus("DELIVERED");
            e.setDeliveredAt(Instant.now());
            e.setLastError(null);
        } catch (Exception ex) {
            e.setStatus("RETRYING");
            String msg = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            e.setLastError(msg.length() > 900 ? msg.substring(0, 900) : msg);
            log.warn("[EVENT RETRY] {} {} attempt {}: {}", e.getTopic(), e.getType(), e.getAttempts(), e.getLastError());
        }
        outbox.save(e);
    }

    @Scheduled(fixedDelay = 15000, initialDelay = 20000)
    public void retry() {
        List<OutboxEvent> due = outbox.findByStatusInAndCreatedAtBeforeAndAttemptsLessThan(
                List.of("PENDING", "RETRYING"), Instant.now().minusSeconds(10), 40);
        for (OutboxEvent e : due) pool.submit(() -> deliver(e.getId()));
    }
}
