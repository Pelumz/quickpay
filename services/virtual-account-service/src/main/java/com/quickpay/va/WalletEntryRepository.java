package com.quickpay.va;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WalletEntryRepository extends JpaRepository<WalletEntry, Long> {
    List<WalletEntry> findTop200ByMerchantIdOrderByIdDesc(String merchantId);

    boolean existsByReferenceAndCategory(String reference, String category);
}
