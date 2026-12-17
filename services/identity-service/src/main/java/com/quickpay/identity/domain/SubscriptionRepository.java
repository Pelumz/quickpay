package com.quickpay.identity.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SubscriptionRepository extends JpaRepository<Subscription, Long> {
    List<Subscription> findByMerchantIdOrderByIdDesc(String merchantId);

    Optional<Subscription> findBySubscriptionId(String id);

    List<Subscription> findByStatusAndNextChargeAtBefore(String status, Instant now);
}
