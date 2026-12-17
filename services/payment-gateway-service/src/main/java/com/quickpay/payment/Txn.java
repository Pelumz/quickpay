package com.quickpay.payment;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "transactions", indexes = {@Index(columnList = "merchantId"), @Index(columnList = "status")})
public class Txn {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String reference;
    private String merchantId;
    private String businessName;
    private String mode;
    private String source;
    private String linkCode;
    private String invoiceRef;
    private String subscriptionId;
    private String planId;
    private String merchantReference;
    private long amount;
    private long fee;
    private long netAmount;
    private long refundedAmount;
    private String currency;
    private String channel;
    private String allowedChannels;
    private String status;
    private String customerId;
    private String customerEmail;
    private String customerName;
    private String customerPhone;
    private String cardBrand;
    private String cardLast4;
    private String cardToken;
    private String transferAccountNumber;
    private String transferBankName;
    private String ussdCode;
    private String otpCode;
    @Column(length = 500)
    private String failureReason;
    private String settlementStatus;
    private String settlementReferenceId;
    private Instant settlementDate;
    private String callbackUrl;
    private String redirectUrl;
    @Column(length = 1000)
    private String metadata;
    private Instant createdAt;
    private Instant paidAt;
}
