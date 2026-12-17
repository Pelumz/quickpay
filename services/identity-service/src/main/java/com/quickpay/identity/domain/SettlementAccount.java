package com.quickpay.identity.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "settlement_accounts")
public class SettlementAccount {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String merchantId;
    private String bankCode;
    private String bankName;
    private String accountNumber;
    private String accountName;
    private boolean primaryAccount;
    private boolean instant;
    private Instant createdAt;
}
