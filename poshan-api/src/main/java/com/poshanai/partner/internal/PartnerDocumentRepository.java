package com.poshanai.partner.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface PartnerDocumentRepository extends Repository<PartnerDocument, UUID> {

    PartnerDocument save(PartnerDocument document);

    Optional<PartnerDocument> findByIdAndVerificationId(UUID id, UUID verificationId);

    List<PartnerDocument> findByVerificationIdOrderByUploadedAt(UUID verificationId);

    @Query("select d from PartnerDocument d where d.result = com.poshanai.partner.CheckResult.PASSED"
            + " and d.validUntil between :from and :to")
    List<PartnerDocument> findPassedEndingBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
