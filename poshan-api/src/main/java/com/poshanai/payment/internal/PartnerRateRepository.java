package com.poshanai.payment.internal;

import java.util.List;
import java.util.UUID;
import org.springframework.data.repository.Repository;

public interface PartnerRateRepository extends Repository<PartnerRate, UUID> {

    PartnerRate save(PartnerRate rate);

    List<PartnerRate> findByOrganisationIdOrderByValidFromDescCreatedAtDesc(UUID organisationId);
}
