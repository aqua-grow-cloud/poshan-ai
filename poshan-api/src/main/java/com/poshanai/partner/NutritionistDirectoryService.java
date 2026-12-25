package com.poshanai.partner;

import com.poshanai.partner.internal.Organisation;
import com.poshanai.partner.internal.OrganisationRepository;
import com.poshanai.partner.internal.Verification;
import com.poshanai.partner.internal.VerificationRepository;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class NutritionistDirectoryService {

    private final OrganisationRepository organisationRepository;
    private final VerificationRepository verificationRepository;

    /** The title appears only after the evidence for it was checked. */
    @Transactional(readOnly = true)
    public NutritionistView of(UUID organisationId) {
        String title = verificationRepository
                .findByOrganisationIdAndKitchenIdIsNull(organisationId)
                .filter(verification -> verification.getStatus() == VerificationStatus.APPROVED)
                .map(Verification::getPublicTitle)
                .orElse(null);
        String name = organisationRepository
                .findById(organisationId)
                .map(Organisation::getName)
                .orElse("");
        return new NutritionistView(organisationId, name, title);
    }
}
