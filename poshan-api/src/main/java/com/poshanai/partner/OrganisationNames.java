package com.poshanai.partner;

import com.poshanai.partner.internal.Organisation;
import com.poshanai.partner.internal.OrganisationRepository;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The names under which partners appear to customers. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class OrganisationNames {

    private final OrganisationRepository organisationRepository;

    @Transactional(readOnly = true)
    public String of(UUID organisationId) {
        return organisationRepository
                .findById(organisationId)
                .map(Organisation::getName)
                .orElse("");
    }
}
