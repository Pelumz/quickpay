package com.quickpay.va;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface WalletRepository extends JpaRepository<Wallet, Long> {
    Optional<Wallet> findByMerchantIdAndWalletType(String merchantId, String type);

    Optional<Wallet> findByAccountNumber(String accountNumber);

    List<Wallet> findByMerchantId(String merchantId);
}
