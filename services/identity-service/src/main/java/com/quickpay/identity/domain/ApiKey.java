package com.quickpay.identity.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "api_keys")
public class ApiKey {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String merchantId;
    private String mode;
    private String publicKey;
    @Column(unique = true)
    private String secretHash;
    private String secretLast4;
    private boolean active;
    private Instant createdAt;
}
