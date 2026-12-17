package com.quickpay.va;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** A settlement waiting for the T+1 batch (merchant banks outside QuickPay MFB). */
@Getter
@Setter
@Entity
@Table(name = "queued_payouts")
public class QueuedPayout {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String merchantId;
    @Column(unique = true)
    private String settlementRef;
    private long amount;
    private String status;
    private String batchId;
    @Column(length = 500)
    private String note;
    private Instant createdAt;
    private Instant processedAt;
}
