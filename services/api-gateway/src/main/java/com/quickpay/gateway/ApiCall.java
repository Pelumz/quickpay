package com.quickpay.gateway;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

/** Log of public merchant API calls (shown to the merchant as "API logs"). */
@Getter
@Setter
@Entity
@Table(name = "api_calls", indexes = @Index(columnList = "merchantId"))
public class ApiCall {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String merchantId;
    private String mode;
    private String method;
    private String path;
    private String ip;
    private int status;
    private long durationMs;
    @Column(length = 500)
    private String error;
    private Instant createdAt;
}
