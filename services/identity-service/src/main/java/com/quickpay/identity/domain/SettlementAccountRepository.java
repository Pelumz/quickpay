package com.quickpay.identity.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SettlementAccountRepository extends JpaRepository<SettlementAccount, Long> {
    List<SettlementAccount> findByMerchantIdOrderByIdAsc(String merchantId);

    Optional<SettlementAccount> findFirstByMerchantIdAndPrimaryAccountTrue(String merchantId);
}
