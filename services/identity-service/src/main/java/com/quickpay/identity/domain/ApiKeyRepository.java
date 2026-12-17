package com.quickpay.identity.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {
    List<ApiKey> findByMerchantIdAndActiveTrue(String merchantId);

    Optional<ApiKey> findBySecretHashAndActiveTrue(String hash);

    Optional<ApiKey> findByPublicKeyAndActiveTrue(String publicKey);
}
