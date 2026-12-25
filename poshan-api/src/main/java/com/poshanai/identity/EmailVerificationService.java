package com.poshanai.identity;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.internal.EmailVerification;
import com.poshanai.identity.internal.EmailVerificationRepository;
import com.poshanai.identity.internal.UserAccount;
import com.poshanai.identity.internal.UserAccountRepository;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.SecretTokens;
import com.poshanai.platform.TooManyRequestsException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Proves that a person controls their email address, with a single-use link that lives for 24 hours. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class EmailVerificationService {

    private static final int MAX_LINKS_PER_HOUR = 5;

    private final EmailVerificationRepository emailVerificationRepository;
    private final UserAccountRepository userAccountRepository;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    /** Asks for a new link; the mail follows. */
    @Transactional
    public void requestAgain(UUID userId) {
        if (emailVerificationRepository.countByUserIdAndCreatedAtAfter(
                        userId, clock.instant().minus(Duration.ofHours(1)))
                >= MAX_LINKS_PER_HOUR) {
            throw new TooManyRequestsException("Too many links were sent. Try again in an hour.");
        }
        applicationEventPublisher.publishEvent(new EmailVerificationRequested(Ids.newId(), userId));
    }

    /** Creates the secret for the mail that is about to be sent. It is returned once and only its hash is kept. */
    @Transactional
    public String issueToken(UUID userId) {
        String token = SecretTokens.newToken();
        emailVerificationRepository.save(EmailVerification.issue(userId, SecretTokens.hash(token), clock.instant()));
        return token;
    }

    @Transactional
    public void verify(String token) {
        Instant now = clock.instant();
        EmailVerification verification = emailVerificationRepository
                .findByTokenHash(SecretTokens.hash(token))
                .filter(found -> found.isUsableAt(now))
                .orElseThrow(() -> new InvalidInputException("This link is not valid any more. Ask for a new one."));
        verification.use(now);
        UserAccount account =
                userAccountRepository.findById(verification.getUserId()).orElseThrow();
        account.verifyEmail(now);
        auditService.record(
                AuditAction.EMAIL_VERIFIED, account.getId(), null, "user_account", account.getId(), Map.of());
    }
}
