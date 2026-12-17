package com.quickpay.va;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "wallets", uniqueConstraints = @UniqueConstraint(columnNames = {"merchantId", "walletType"}))
public class Wallet {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String merchantId;
    private String businessName;
    private String walletType;
    @Column(unique = true)
    private String accountNumber;
    private String accountName;
    private String bankName;
    private long balance;
    @Version
    private long version;
    private Instant createdAt;
}
