package com.quickpay.payout;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "payouts", indexes = @Index(columnList = "merchantId"))
public class Payout {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String payoutRef;
    private String merchantId;
    private String payoutType;
    private String sourceWallet;
    private long amount;
    private long fee;
    private String bankCode;
    private String bankName;
    private String accountNumber;
    private String accountName;
    @Column(length = 300)
    private String narration;
    private String status;
    private String sessionId;
    private String batchRef;
    private String sourceReference;
    @Column(length = 500)
    private String failureReason;
    private String initiatedBy;
    private String reviewedBy;
    private Instant createdAt;
    private Instant completedAt;
}
