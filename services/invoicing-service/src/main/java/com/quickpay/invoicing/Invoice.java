package com.quickpay.invoicing;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;

@Getter
@Setter
@Entity
@Table(name = "invoices", indexes = @Index(columnList = "merchantId"))
public class Invoice {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String invoiceRef;
    private String merchantId;
    private String businessName;
    private String customerId;
    private String customerEmail;
    private String customerName;
    @Lob
    @Column(columnDefinition = "text")
    private String itemsJson;
    private long subtotal;
    private long discount;
    private long vat;
    private long total;
    private boolean applyVat;
    private LocalDate dueDate;
    private String status;
    @Column(length = 1000)
    private String note;
    private String mode;
    private String paymentRef;
    private int remindersSent;
    private Instant paidAt;
    private Instant sentAt;
    private Instant createdAt;
}
