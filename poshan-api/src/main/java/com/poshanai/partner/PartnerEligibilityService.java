package com.poshanai.partner;

import com.poshanai.partner.internal.PartnerDocument;
import com.poshanai.partner.internal.PartnerDocumentRepository;
import com.poshanai.partner.internal.Verification;
import com.poshanai.partner.internal.VerificationRepository;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Whether a partner may get work on a day: approved, and every mandatory document checked and still valid. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PartnerEligibilityService {

    private final VerificationRepository verificationRepository;
    private final PartnerDocumentRepository partnerDocumentRepository;

    @Transactional(readOnly = true)
    public boolean kitchenMayWork(UUID kitchenId, LocalDate day) {
        return verificationRepository
                .findByKitchenId(kitchenId)
                .filter(verification -> mayWork(verification, day))
                .isPresent();
    }

    /** For nutritionists and delivery partners, which are checked as a whole. */
    @Transactional(readOnly = true)
    public boolean organisationMayWork(UUID organisationId, LocalDate day) {
        return verificationRepository
                .findByOrganisationIdAndKitchenIdIsNull(organisationId)
                .filter(verification -> mayWork(verification, day))
                .isPresent();
    }

    /** Chilled food goes only to approved partners with insulated transport. */
    @Transactional(readOnly = true)
    public boolean mayDeliverChilled(UUID organisationId, LocalDate day) {
        return verificationRepository
                .findByOrganisationIdAndKitchenIdIsNull(organisationId)
                .filter(verification -> verification.getType() == OrganisationType.DELIVERY
                        && verification.isInsulatedTransport()
                        && mayWork(verification, day))
                .isPresent();
    }

    Set<DocumentType> missingOn(Verification verification, LocalDate day) {
        Set<DocumentType> missing =
                EnumSet.copyOf(DocumentType.mandatoryFor(verification.getType(), verification.getVehicle()));
        partnerDocumentRepository.findByVerificationIdOrderByUploadedAt(verification.getId()).stream()
                .filter(document -> document.countsOn(day))
                .map(PartnerDocument::getType)
                .forEach(missing::remove);
        return missing;
    }

    private boolean mayWork(Verification verification, LocalDate day) {
        return verification.getStatus() == VerificationStatus.APPROVED
                && missingOn(verification, day).isEmpty();
    }
}
