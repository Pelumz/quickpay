package com.quickpay.common.events;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "event_outbox", indexes = @Index(columnList = "status"))
public class OutboxEvent {
    @Id
    private String id;
    private String topic;
    private String type;
    private String source;
    @Lob
    @Column(columnDefinition = "text")
    private String payload;
    private String status;
    private int attempts;
    @Column(length = 1000)
    private String lastError;
    private Instant createdAt;
    private Instant deliveredAt;
}
