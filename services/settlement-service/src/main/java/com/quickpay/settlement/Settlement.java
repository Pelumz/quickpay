package com.quickpay.settlement;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "settlements", indexes = @Index(columnList = "merchantId"))
public class Settlement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String settlementRef;
    @Column(unique = true)
    private String transactionRef;
    private String merchantId;
    private String businessName;
    private String mode;
    private String channel;
    private long amount;
    @Column(precision = 6, scale = 3)
    private BigDecimal feePercent;
    private long fee;
    private long referralCommission;
    private String referrerMerchantId;
    private long netAmount;
    private String payoutType;
    private String status;
    private String payoutRef;
    private String destination;
    private Instant createdAt;
    private Instant settledAt;
}
