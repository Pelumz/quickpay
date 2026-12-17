package com.quickpay.va;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface QueuedPayoutRepository extends JpaRepository<QueuedPayout, Long> {
    List<QueuedPayout> findByStatus(String status);

    List<QueuedPayout> findByMerchantIdAndStatus(String merchantId, String status);

    List<QueuedPayout> findTop100ByOrderByIdDesc();
}
