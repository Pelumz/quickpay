package com.quickpay.identity.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "payment_links")
public class PaymentLink {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String code;
    private String merchantId;
    private String name;
    @Column(length = 1000)
    private String description;
    private String linkType;
    private Long amount;
    private String planId;
    private String mode;
    private String status;
    private Instant expiresAt;
    private Integer maxPayments;
    private int paymentsCount;
    private long totalCollected;
    private String redirectUrl;
    private String channels;
    private Instant createdAt;
}
