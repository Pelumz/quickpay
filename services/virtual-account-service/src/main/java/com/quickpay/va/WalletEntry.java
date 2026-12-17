package com.quickpay.va;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "wallet_entries", indexes = @Index(columnList = "merchantId"))
public class WalletEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long walletId;
    private String merchantId;
    private String walletType;
    private String direction;
    private String category;
    private long amount;
    private long balanceAfter;
    private String reference;
    @Column(length = 500)
    private String narration;
    private Instant createdAt;
}
