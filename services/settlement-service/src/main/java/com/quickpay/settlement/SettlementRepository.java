package com.quickpay.settlement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SettlementRepository extends JpaRepository<Settlement, Long> {
    Optional<Settlement> findByTransactionRef(String ref);

    Optional<Settlement> findBySettlementRef(String ref);

    List<Settlement> findByMerchantIdOrderByIdDesc(String merchantId);

    List<Settlement> findByReferrerMerchantIdOrderByIdDesc(String merchantId);

    List<Settlement> findAllByOrderByIdDesc();
}
