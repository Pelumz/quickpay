package com.quickpay.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OtpCodeRepository extends JpaRepository<OtpCode, Long> {
    Optional<OtpCode> findFirstByEmailIgnoreCaseAndPurposeAndUsedFalseOrderByIdDesc(String email, String purpose);
}
