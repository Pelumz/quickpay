package com.quickpay.settlement;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "pricing")
public class Pricing {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String scopeKey;
    private String merchantId;
    @Column(precision = 6, scale = 3)
    private BigDecimal feePercent;
    private Long feeCap;
    @Column(precision = 6, scale = 3)
    private BigDecimal referralPercent;
    private Instant updatedAt;
    private String updatedBy;
}
