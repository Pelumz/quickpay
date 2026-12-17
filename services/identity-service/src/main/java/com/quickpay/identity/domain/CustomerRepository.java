package com.quickpay.identity.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
    List<Customer> findByMerchantIdOrderByIdDesc(String merchantId);

    Optional<Customer> findByCustomerId(String customerId);

    Optional<Customer> findFirstByMerchantIdAndEmailIgnoreCase(String merchantId, String email);
}
