package com.poshanai.identity;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditLog;
import com.poshanai.identity.internal.ConsentRecord;
import com.poshanai.identity.internal.ConsentRecordRepository;
import com.poshanai.platform.ApiProblem;
import com.poshanai.platform.Ids;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records the consents a user has given. Records are only added; nothing is edited or deleted here. */
@Service
public class Consents {

    private final ConsentRecordRepository records;
    private final AuditLog audit;
    private final Clock clock;

    Consents(ConsentRecordRepository records, AuditLog audit, Clock clock) {
        this.records = records;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public boolean hasNoAllergyDeclaration(UUID userId) {
        return records.existsByUserIdAndTypeAndTextVersionAndWithdrawnAtIsNull(
                userId, ConsentType.NO_ALLERGY_DECLARATION, ConsentTexts.NO_ALLERGY_DECLARATION_VERSION);
    }

    /** Idempotent: declaring again for the same text version adds nothing. */
    @Transactional
    public void grantNoAllergyDeclaration(UUID userId, String textVersion) {
        if (!ConsentTexts.NO_ALLERGY_DECLARATION_VERSION.equals(textVersion)) {
            throw ApiProblem.badRequest("The declaration text has changed. Reload the page and read it again.");
        }
        if (hasNoAllergyDeclaration(userId)) {
            return;
        }
        ConsentRecord record = records.save(new ConsentRecord(
                Ids.newId(), userId, ConsentType.NO_ALLERGY_DECLARATION, textVersion, clock.instant()));
        audit.record(
                AuditAction.CONSENT_GRANTED,
                userId,
                null,
                "consent_record",
                record.getId(),
                Map.of("type", ConsentType.NO_ALLERGY_DECLARATION.name(), "textVersion", textVersion));
    }
}
