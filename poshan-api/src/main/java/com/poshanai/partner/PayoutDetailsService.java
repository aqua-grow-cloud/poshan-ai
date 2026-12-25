package com.poshanai.partner;

import com.poshanai.partner.internal.VerificationRepository;
import java.util.EnumSet;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Whether we know where to send a partner's money. The details themselves are shown only in the verification. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PayoutDetailsService {

    private final VerificationRepository verificationRepository;

    @Transactional(readOnly = true)
    public boolean known(UUID organisationId) {
        return verificationRepository.findByOrganisationId(organisationId).stream()
                .anyMatch(verification -> verification.getIban() != null
                        && EnumSet.of(VerificationStatus.APPROVED, VerificationStatus.SUSPENDED)
                                .contains(verification.getStatus()));
    }
}
