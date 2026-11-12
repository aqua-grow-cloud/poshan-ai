package com.poshanai.identity;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditLog;
import com.poshanai.identity.internal.ConsentRecord;
import com.poshanai.identity.internal.ConsentRecordRepository;
import com.poshanai.platform.ApiProblem;
import com.poshanai.platform.Ids;
import jakarta.persistence.EntityManager;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records the consents a user has given. Records are only added; nothing is edited or deleted here. */
@Service
public class Consents {

    /**
     * Version of the "no food allergies" declaration text shown by the web app. Change it whenever the
     * wording changes, so everyone has to declare again.
     */
    public static final String NO_ALLERGY_DECLARATION_VERSION = "2026-11-v1";

    private final ConsentRecordRepository records;
    private final EntityManager entityManager;
    private final AuditLog audit;

    Consents(ConsentRecordRepository records, EntityManager entityManager, AuditLog audit) {
        this.records = records;
        this.entityManager = entityManager;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public boolean hasNoAllergyDeclaration(UUID userId) {
        return records.existsByUserIdAndTypeAndTextVersionAndWithdrawnAtIsNull(
                userId, ConsentType.NO_ALLERGY_DECLARATION, NO_ALLERGY_DECLARATION_VERSION);
    }

    /** Idempotent: declaring again for the same text version adds nothing. */
    @Transactional
    public void grantNoAllergyDeclaration(UUID userId, String textVersion) {
        if (!NO_ALLERGY_DECLARATION_VERSION.equals(textVersion)) {
            throw ApiProblem.badRequest("The declaration text has changed. Reload the page and read it again.");
        }
        if (hasNoAllergyDeclaration(userId)) {
            return;
        }
        UUID id = Ids.newId();
        entityManager.persist(
                new ConsentRecord(id, userId, ConsentType.NO_ALLERGY_DECLARATION, NO_ALLERGY_DECLARATION_VERSION));
        audit.record(
                AuditAction.CONSENT_GRANTED,
                userId,
                null,
                "consent_record",
                id,
                Map.of("type", ConsentType.NO_ALLERGY_DECLARATION.name(), "textVersion", textVersion));
    }
}
