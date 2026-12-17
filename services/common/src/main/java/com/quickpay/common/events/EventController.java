package com.quickpay.common.events;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
public class EventController {
    private final List<EventHandler> handlers;
    private final InboxEventRepository inbox;
    private final OutboxEventRepository outbox;
    private final String service;

    public EventController(List<EventHandler> handlers, InboxEventRepository inbox, OutboxEventRepository outbox,
                           @Value("${qp.service-name}") String service) {
        this.handlers = handlers;
        this.inbox = inbox;
        this.outbox = outbox;
        this.service = service;
    }

    @PostMapping("/internal/events")
    public ResponseEntity<Map<String, Object>> receive(@RequestBody QpEvent event) {
        InboxEvent seen = inbox.findById(event.id()).orElse(null);
        if (seen != null && "PROCESSED".equals(seen.getStatus())) {
            return ResponseEntity.ok(Map.of("status", "DUPLICATE_IGNORED"));
        }
        InboxEvent rec = seen != null ? seen : new InboxEvent();
        rec.setId(event.id());
        rec.setTopic(event.topic());
        rec.setType(event.type());
        rec.setSource(event.source());
        rec.setReceivedAt(Instant.now());
        try {
            for (EventHandler h : handlers) {
                if (h.topics().contains(event.topic())) h.handle(event);
            }
            rec.setStatus("PROCESSED");
            rec.setError(null);
            inbox.save(rec);
            log.info("[EVENT IN] {} {} from {}", event.topic(), event.type(), event.source());
            return ResponseEntity.ok(Map.of("status", "PROCESSED"));
        } catch (Exception ex) {
            rec.setStatus("FAILED");
            String m = String.valueOf(ex.getMessage());
            rec.setError(m.length() > 900 ? m.substring(0, 900) : m);
            inbox.save(rec);
            log.warn("[EVENT FAIL] {} {}: {}", event.topic(), event.type(), m);
            return ResponseEntity.status(500).body(Map.of("error", m));
        }
    }

    @GetMapping("/internal/events/recent")
    public Map<String, Object> recent(@RequestParam(defaultValue = "30") int limit) {
        return Map.of("service", service,
                "outbox", outbox.findAllByOrderByCreatedAtDesc(PageRequest.of(0, limit)).stream().map(e -> Map.of(
                        "id", e.getId(), "topic", e.getTopic(), "type", e.getType(), "status", e.getStatus(),
                        "attempts", e.getAttempts(), "createdAt", e.getCreatedAt().toString(),
                        "error", e.getLastError() == null ? "" : e.getLastError())).toList(),
                "inbox", inbox.findAllByOrderByReceivedAtDesc(PageRequest.of(0, limit)).stream().map(e -> Map.of(
                        "id", e.getId(), "topic", e.getTopic(), "type", e.getType(), "source", e.getSource(),
                        "status", e.getStatus(), "receivedAt", e.getReceivedAt().toString())).toList());
    }
}
