package com.quickpay.dispute;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DisputeRepository extends JpaRepository<Dispute, Long> {
    Optional<Dispute> findByDisputeRef(String ref);

    List<Dispute> findByMerchantIdOrderByIdDesc(String merchantId);

    List<Dispute> findAllByOrderByIdDesc();

    boolean existsByTransactionRefAndStatusNotIn(String ref, List<String> status);
}
