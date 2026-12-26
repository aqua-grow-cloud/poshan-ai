package com.poshanai.payment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.market.MarketService;
import com.poshanai.partner.OrganisationAccessService;
import com.poshanai.partner.OrganisationMarketService;
import com.poshanai.payment.internal.PartnerRate;
import com.poshanai.payment.internal.PartnerRateRepository;
import com.poshanai.platform.OperationNotAllowedException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What each partner is paid per piece of work. Work keeps the rate it was accepted at. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class PartnerRateService {

    private final PartnerRateRepository partnerRateRepository;
    private final OrganisationAccessService organisationAccessService;
    private final OrganisationMarketService organisationMarketService;
    private final MarketService marketService;
    private final StaffAccessService staffAccessService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional
    public List<PartnerRateView> set(
            AccountView caller, UUID organisationId, RateKind kind, int amountCents, LocalDate validFrom) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        if (organisationAccessService.worksFor(caller.id(), organisationId)) {
            throw new OperationNotAllowedException("You cannot decide what your own organisation is paid.");
        }
        marketService.require(organisationMarketService.of(organisationId)).requirePrice(amountCents);
        partnerRateRepository.save(
                new PartnerRate(organisationId, kind, amountCents, validFrom, caller.id(), clock.instant()));
        auditService.recordForOrganisation(
                AuditAction.PARTNER_RATE_SET,
                caller.id(),
                organisationId,
                "organisation",
                organisationId,
                Map.of(
                        "kind", kind.name(),
                        "amountCents", String.valueOf(amountCents),
                        "validFrom", validFrom.toString()));
        return of(organisationId);
    }

    @Transactional(readOnly = true)
    public List<PartnerRateView> forFinance(AccountView caller, UUID organisationId) {
        staffAccessService.require(caller, StaffPermission.FINANCE);
        return of(organisationId);
    }

    @Transactional(readOnly = true)
    public List<PartnerRateView> mine(AccountView caller, UUID organisationId) {
        organisationAccessService.requireOwner(caller, organisationId);
        return of(organisationId);
    }

    /** Empty when nothing has been agreed for that day. */
    @Transactional(readOnly = true)
    public Optional<Integer> on(UUID organisationId, RateKind kind, LocalDate day) {
        return partnerRateRepository.findByOrganisationIdOrderByValidFromDescCreatedAtDesc(organisationId).stream()
                .filter(rate -> rate.getKind() == kind && !rate.getValidFrom().isAfter(day))
                .findFirst()
                .map(PartnerRate::getAmountCents);
    }

    private List<PartnerRateView> of(UUID organisationId) {
        return partnerRateRepository.findByOrganisationIdOrderByValidFromDescCreatedAtDesc(organisationId).stream()
                .map(rate -> new PartnerRateView(rate.getKind(), rate.getAmountCents(), rate.getValidFrom()))
                .toList();
    }
}
