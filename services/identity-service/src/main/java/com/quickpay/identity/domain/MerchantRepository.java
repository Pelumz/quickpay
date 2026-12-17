package com.quickpay.identity.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MerchantRepository extends JpaRepository<Merchant, String> {
    Optional<Merchant> findByReferralCodeIgnoreCase(String code);

    List<Merchant> findByReferredBy(String merchantId);

    List<Merchant> findAllByOrderByCreatedAtDesc();
}
