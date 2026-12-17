package com.quickpay.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface TxnRepository extends JpaRepository<Txn, Long> {
    Optional<Txn> findByReference(String reference);

    Optional<Txn> findFirstByMerchantIdAndMerchantReference(String merchantId, String merchantReference);

    List<Txn> findByMerchantIdOrderByIdDesc(String merchantId);

    List<Txn> findAllByOrderByIdDesc();

    List<Txn> findByCreatedAtAfter(Instant after);

    List<Txn> findByStatusInAndCreatedAtBefore(List<String> status, Instant before);
}
