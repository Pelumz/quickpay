package com.quickpay.payout;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(name = "transaction_pins")
public class TransactionPin {
    @Id
    private String merchantId;
    private String pinHash;
    private int failedAttempts;
    private Instant lockedUntil;
    private Instant updatedAt;
}
