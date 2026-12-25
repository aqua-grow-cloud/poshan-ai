package com.poshanai.identity.internal;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface EmailVerificationRepository extends Repository<EmailVerification, UUID> {

    EmailVerification save(EmailVerification verification);

    Optional<EmailVerification> findByTokenHash(String tokenHash);

    long countByUserIdAndCreatedAtAfter(UUID userId, Instant since);
}
