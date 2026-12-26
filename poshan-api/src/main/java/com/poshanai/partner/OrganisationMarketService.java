package com.poshanai.partner;

import com.poshanai.partner.internal.Organisation;
import com.poshanai.partner.internal.OrganisationRepository;
import com.poshanai.platform.ResourceNotFoundException;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The market a partner works in. It never changes, so everything the partner makes belongs to it as well. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class OrganisationMarketService {

    private final OrganisationRepository organisationRepository;

    @Transactional(readOnly = true)
    public String of(UUID organisationId) {
        return organisationRepository
                .findById(organisationId)
                .map(Organisation::getMarket)
                .orElseThrow(() -> new ResourceNotFoundException("This organisation does not exist."));
    }
}
