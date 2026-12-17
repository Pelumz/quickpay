package com.quickpay.common.events;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "event_inbox")
public class InboxEvent {
    @Id
    private String id;
    private String topic;
    private String type;
    private String source;
    private String status;
    @Column(length = 1000)
    private String error;
    private Instant receivedAt;
}
