package com.quickpay.identity.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "plans")
public class Plan {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String planId;
    private String merchantId;
    private String name;
    @Column(length = 500)
    private String description;
    private long amount;
    private String billingInterval;
    private Integer totalCharges;
    private String status;
    private Instant createdAt;
}
