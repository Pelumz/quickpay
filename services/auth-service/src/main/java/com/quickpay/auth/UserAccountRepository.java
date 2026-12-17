package com.quickpay.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    Optional<UserAccount> findByEmailIgnoreCase(String email);

    Optional<UserAccount> findByInviteToken(String token);

    List<UserAccount> findByStatus(String status);

    List<UserAccount> findAllByOrderByIdDesc();
}
