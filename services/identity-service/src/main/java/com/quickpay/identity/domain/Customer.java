package com.quickpay.identity.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "customers")
public class Customer {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(unique = true)
    private String customerId;
    private String merchantId;
    private String firstName;
    private String lastName;
    private String email;
    private String phone;
    private boolean blacklisted;
    private Instant createdAt;
}
