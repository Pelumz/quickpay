package com.quickpay.audit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {
    List<ActivityLog> findTop300ByMerchantIdOrderByIdDesc(String merchantId);

    List<ActivityLog> findTop500ByOrderByIdDesc();
}
