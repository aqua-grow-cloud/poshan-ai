package com.poshanai.partner;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.market.Market;
import com.poshanai.market.MarketService;
import com.poshanai.partner.internal.Kitchen;
import com.poshanai.partner.internal.KitchenRepository;
import com.poshanai.partner.internal.OrganisationMembershipRepository;
import com.poshanai.partner.internal.OrganisationMembershipStatus;
import com.poshanai.partner.internal.Verification;
import com.poshanai.partner.internal.VerificationRepository;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.servicearea.CoverageService;
import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Kitchens of a partner. Each one is checked on its own before it gets work. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class KitchenService {

    private final KitchenRepository kitchenRepository;
    private final VerificationRepository verificationRepository;
    private final OrganisationMembershipRepository organisationMembershipRepository;
    private final OrganisationAccessService organisationAccessService;
    private final CoverageService coverageService;
    private final MarketService marketService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional
    public KitchenView create(AccountView caller, UUID organisationId, NewKitchen input) {
        MyOrganisationView organisation = organisationAccessService.requireOwner(caller, organisationId);
        if (organisation.type() != OrganisationType.KITCHEN) {
            throw new BusinessRuleViolationException("Only a kitchen organisation can have kitchens.");
        }
        NewKitchen checked = new NewKitchen(
                input.name(),
                marketService.require(organisation.market()).check(input.place()),
                input.phone(),
                input.facilities(),
                input.allergens());
        UUID areaId = coverageService
                .areaOf(organisation.market(), checked.place().postcode())
                .orElseThrow(() -> new BusinessRuleViolationException(
                        "This address is in none of our areas yet. Ask us about your area first."));
        Kitchen kitchen = kitchenRepository.save(new Kitchen(organisationId, areaId, checked, clock.instant()));
        verificationRepository.save(
                new Verification(organisationId, kitchen.getId(), OrganisationType.KITCHEN, clock.instant()));
        auditService.recordForOrganisation(
                AuditAction.KITCHEN_CREATED, caller.id(), organisationId, "kitchen", kitchen.getId(), Map.of());
        return toView(kitchen);
    }

    /** Owners see every kitchen of the organisation, staff the ones they work in. */
    @Transactional(readOnly = true)
    public List<KitchenView> mine(AccountView caller, UUID organisationId) {
        organisationAccessService.requireMember(caller, organisationId);
        return kitchenRepository.findByOrganisationIdOrderByName(organisationId).stream()
                .filter(kitchen -> access(caller, kitchen).isPresent())
                .map(this::toView)
                .toList();
    }

    /** The one gate to everything of a kitchen. Another kitchen gives the same 404 as one that does not exist. */
    @Transactional(readOnly = true)
    public KitchenAccess requireAccess(AccountView caller, UUID kitchenId) {
        return kitchenRepository
                .findById(kitchenId)
                .flatMap(kitchen -> access(caller, kitchen))
                .orElseThrow(() -> organisationAccessService.refused(caller, "kitchen", kitchenId));
    }

    @Transactional(readOnly = true)
    public Optional<KitchenView> find(UUID kitchenId) {
        return kitchenRepository.findById(kitchenId).map(this::toView);
    }

    /** The number for the label; empty where the market asks for none. */
    @Transactional(readOnly = true)
    public Optional<String> foodLicenceOf(UUID kitchenId) {
        return verificationRepository.findByKitchenId(kitchenId).map(Verification::getFoodLicence);
    }

    @Transactional(readOnly = true)
    public List<KitchenView> inArea(UUID areaId) {
        return kitchenRepository.findByAreaIdOrderByName(areaId).stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<UUID, String> namesOf(Collection<UUID> kitchenIds) {
        return kitchenRepository.findByIdIn(kitchenIds).stream()
                .collect(Collectors.toMap(Kitchen::getId, Kitchen::getName));
    }

    private Optional<KitchenAccess> access(AccountView caller, Kitchen kitchen) {
        return organisationMembershipRepository
                .findByOrganisationIdAndUserIdAndStatus(
                        kitchen.getOrganisationId(), caller.id(), OrganisationMembershipStatus.ACTIVE)
                .filter(membership ->
                        membership.isOwner() || membership.getKitchenIds().contains(kitchen.getId()))
                .map(membership -> new KitchenAccess(
                        kitchen.getId(),
                        kitchen.getOrganisationId(),
                        kitchen.getAreaId(),
                        membership.isOwner(),
                        membership.isOwner() || membership.isMayAcceptWork(),
                        membership.getHygieneConfirmedAt() != null));
    }

    private KitchenView toView(Kitchen kitchen) {
        Market market = marketService.require(coverageService.marketOf(kitchen.getAreaId()));
        return new KitchenView(
                kitchen.getId(),
                kitchen.getOrganisationId(),
                kitchen.getName(),
                String.join(", ", market.lines(kitchen.place())),
                kitchen.getPhone(),
                kitchen.getFacilities(),
                kitchen.getAreaId(),
                new TreeSet<>(kitchen.getAllergens()));
    }
}
