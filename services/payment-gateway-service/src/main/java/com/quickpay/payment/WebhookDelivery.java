package com.quickpay.payment;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "webhook_deliveries")
public class WebhookDelivery {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String merchantId;
    private String reference;
    private String event;
    private String url;
    @Lob
    @Column(columnDefinition = "text")
    private String payload;
    private String signature;
    private Integer statusCode;
    private boolean success;
    private int attempts;
    @Column(length = 500)
    private String error;
    private Instant createdAt;
    private Instant lastAttemptAt;
}
