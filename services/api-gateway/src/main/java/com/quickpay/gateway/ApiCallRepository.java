package com.quickpay.gateway;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApiCallRepository extends JpaRepository<ApiCall, Long> {
    List<ApiCall> findTop100ByMerchantIdOrderByIdDesc(String merchantId);
}
