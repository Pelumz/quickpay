package com.quickpay.identity.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PlanRepository extends JpaRepository<Plan, Long> {
    List<Plan> findByMerchantIdOrderByIdDesc(String merchantId);

    Optional<Plan> findByPlanId(String planId);
}
