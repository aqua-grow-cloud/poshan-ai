package com.poshanai.identity;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.internal.ConsentRecord;
import com.poshanai.identity.internal.ConsentRecordRepository;
import com.poshanai.platform.InvalidInputException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records the consents a user has given. Records are only added; nothing is edited or deleted here. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class ConsentService {

    private final ConsentRecordRepository consentRecordRepository;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public boolean hasNoAllergyDeclaration(UUID userId) {
        return consentRecordRepository.existsByUserIdAndTypeAndTextVersionAndWithdrawnAtIsNull(
                userId, ConsentType.NO_ALLERGY_DECLARATION, ConsentTexts.NO_ALLERGY_DECLARATION_VERSION);
    }

    /** When the person gave the current declaration, if they have. */
    @Transactional(readOnly = true)
    public Optional<Instant> noAllergyDeclaredAt(UUID userId) {
        return consentRecordRepository
                .findFirstByUserIdAndTypeAndTextVersionAndWithdrawnAtIsNullOrderByGrantedAtDesc(
                        userId, ConsentType.NO_ALLERGY_DECLARATION, ConsentTexts.NO_ALLERGY_DECLARATION_VERSION)
                .map(ConsentRecord::getGrantedAt);
    }

    /** Idempotent: declaring again for the same text version adds nothing. */
    @Transactional
    public void grantNoAllergyDeclaration(UUID userId, String textVersion) {
        if (!ConsentTexts.isCurrentNoAllergyDeclaration(textVersion)) {
            throw new InvalidInputException("The declaration text has changed. Reload the page and read it again.");
        }
        if (hasNoAllergyDeclaration(userId)) {
            return;
        }
        ConsentRecord record = consentRecordRepository.save(
                ConsentRecord.granted(userId, ConsentType.NO_ALLERGY_DECLARATION, textVersion, clock.instant()));
        auditService.record(
                AuditAction.CONSENT_GRANTED,
                userId,
                null,
                "consent_record",
                record.getId(),
                Map.of("type", record.getType().name(), "textVersion", textVersion));
    }
}
