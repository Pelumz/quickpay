package com.quickpay.dispute;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** Merchant complaint / support ticket to QuickPay. */
@Getter
@Setter
@Entity
@Table(name = "support_tickets")
public class Ticket {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String ticketRef;
    private String merchantId;
    private String createdBy;
    private String category;
    private String subject;
    @Lob
    @Column(columnDefinition = "text")
    private String thread;
    private String status;
    private Instant createdAt;
    private Instant updatedAt;
}
