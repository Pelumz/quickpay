package com.quickpay.identity.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentLinkRepository extends JpaRepository<PaymentLink, Long> {
    List<PaymentLink> findByMerchantIdOrderByIdDesc(String merchantId);

    Optional<PaymentLink> findByCode(String code);
}
