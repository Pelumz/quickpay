package com.quickpay.payout;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PayoutRepository extends JpaRepository<Payout, Long> {
    Optional<Payout> findByPayoutRef(String ref);

    Optional<Payout> findFirstBySourceReference(String ref);

    List<Payout> findByMerchantIdOrderByIdDesc(String merchantId);

    List<Payout> findAllByOrderByIdDesc();
}
