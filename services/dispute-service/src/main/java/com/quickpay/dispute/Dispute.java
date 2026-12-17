package com.quickpay.dispute;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "disputes", indexes = @Index(columnList = "merchantId"))
public class Dispute {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String disputeRef;
    private String merchantId;
    private String businessName;
    private String transactionRef;
    private long amount;
    private String category;
    private String raisedBy;
    private String customerEmail;
    @Column(length = 2000)
    private String reason;
    private String status;
    @Column(length = 2000)
    private String merchantResponse;
    private boolean merchantAccepted;
    private String winner;
    @Column(length = 1000)
    private String resolutionNote;
    private String resolvedBy;
    private Instant respondBy;
    private Instant createdAt;
    private Instant respondedAt;
    private Instant resolvedAt;
}
