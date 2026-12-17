package com.quickpay.invoicing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface InvoiceRepository extends JpaRepository<Invoice, Long> {
    Optional<Invoice> findByInvoiceRef(String ref);

    List<Invoice> findByMerchantIdOrderByIdDesc(String merchantId);

    List<Invoice> findByStatusAndDueDateBefore(String status, LocalDate date);
}
