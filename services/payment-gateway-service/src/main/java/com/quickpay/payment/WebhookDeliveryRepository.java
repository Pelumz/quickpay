package com.quickpay.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface WebhookDeliveryRepository extends JpaRepository<WebhookDelivery, Long> {
    List<WebhookDelivery> findTop50ByMerchantIdOrderByIdDesc(String merchantId);
}
