package com.quickpay.role;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MemberRepository extends JpaRepository<Member, Long> {
    List<Member> findByMerchantIdOrderByIdAsc(String merchantId);

    Optional<Member> findByMerchantIdAndEmailIgnoreCase(String merchantId, String email);
}
