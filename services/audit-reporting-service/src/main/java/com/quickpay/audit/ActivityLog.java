package com.quickpay.audit;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "activity_logs", indexes = @Index(columnList = "merchantId"))
public class ActivityLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String merchantId;
    private String actorEmail;
    private String actorRole;
    private String action;
    @Column(length = 1000)
    private String details;
    private String sourceService;
    private String eventId;
    private Instant createdAt;
}
