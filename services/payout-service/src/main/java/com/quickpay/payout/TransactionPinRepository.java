package com.quickpay.payout;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionPinRepository extends JpaRepository<TransactionPin, String> {
}
