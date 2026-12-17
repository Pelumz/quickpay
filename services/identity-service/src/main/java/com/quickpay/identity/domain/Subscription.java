package com.quickpay.identity.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "subscriptions")
public class Subscription {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String subscriptionId;
    private String merchantId;
    private String customerId;
    private String customerEmail;
    private String customerName;
    private String planId;
    private String planName;
    private String linkCode;
    private String cardToken;
    private String cardLast4;
    private long amount;
    private String billingInterval;
    private Integer totalCharges;
    private int chargesDone;
    private int failedAttempts;
    private String status;
    private String mode;
    private Instant nextChargeAt;
    private Instant lastChargedAt;
    private Instant createdAt;
}
