package com.poshanai.servicearea;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.market.Market;
import com.poshanai.market.MarketService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.internal.Area;
import com.poshanai.servicearea.internal.AreaRepository;
import com.poshanai.servicearea.internal.OpeningRequests;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Setting up areas and opening them for customers. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AreaAdministrationService {

    private final AreaRepository areaRepository;
    private final OpeningRequests openingRequests;
    private final AreaReadiness areaReadiness;
    private final MarketService marketService;
    private final StaffAccessService staffAccessService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<AreaView> all(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        return areaRepository.findAllByOrderByName().stream()
                .map(AreaAdministrationService::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PostcodeDemandView> demand(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        return openingRequests.demand();
    }

    @Transactional
    public AreaView create(AccountView caller, String marketCode, String name, Set<String> postcodes) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        Market market = marketService.require(marketCode);
        Area area = areaRepository.save(new Area(
                market.code(), name.strip(), market.timeZone(), free(market, postcodes, null), clock.instant()));
        record(AuditAction.AREA_CREATED, caller, area);
        return toView(area);
    }

    @Transactional
    public AreaView changePostcodes(AccountView caller, UUID areaId, Set<String> postcodes) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        Area area = find(areaId);
        area.replacePostcodes(free(marketService.require(area.getMarket()), postcodes, areaId), clock.instant());
        record(AuditAction.AREA_CHANGED, caller, area);
        return toView(area);
    }

    /** What is missing before this area may open. */
    @Transactional(readOnly = true)
    public List<String> readiness(AccountView caller, UUID areaId) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        return areaReadiness.missingFor(find(areaId).getId());
    }

    @Transactional
    public AreaView open(AccountView caller, UUID areaId) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        Area area = find(areaId);
        Market market = marketService.require(area.getMarket());
        if (!market.open()) {
            throw new BusinessRuleViolationException(market.name() + " is not open for customers yet.");
        }
        List<String> missing = areaReadiness.missingFor(areaId);
        if (!missing.isEmpty()) {
            throw new BusinessRuleViolationException("This area cannot open yet: " + String.join("; ", missing) + ".");
        }
        area.open(clock.instant());
        record(AuditAction.AREA_OPENED, caller, area);
        applicationEventPublisher.publishEvent(new AreaOpened(areaId, area.getName()));
        return toView(area);
    }

    @Transactional
    public AreaView close(AccountView caller, UUID areaId) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        Area area = find(areaId);
        area.close(clock.instant());
        record(AuditAction.AREA_CLOSED, caller, area);
        return toView(area);
    }

    /** The postcodes as we keep them, if no other area of the market has one of them. */
    private Set<String> free(Market market, Set<String> input, UUID ownAreaId) {
        if (input.isEmpty()) {
            throw new InvalidInputException("An area needs at least one " + market.postcodeName() + ".");
        }
        Set<String> postcodes = input.stream().map(market::postcode).collect(Collectors.toSet());
        areaRepository.findByPostcodes(market.code(), postcodes).stream()
                .filter(area -> !area.getId().equals(ownAreaId))
                .findFirst()
                .ifPresent(area -> {
                    throw new BusinessRuleViolationException(
                            "At least one postcode already belongs to " + area.getName() + ".");
                });
        return postcodes;
    }

    private Area find(UUID areaId) {
        return areaRepository
                .findById(areaId)
                .orElseThrow(() -> new ResourceNotFoundException("This area does not exist."));
    }

    private void record(AuditAction action, AccountView caller, Area area) {
        auditService.record(
                action,
                caller.id(),
                null,
                "area",
                area.getId(),
                Map.of(
                        "status", area.getStatus().name(),
                        "postcodes", String.valueOf(area.getPostcodes().size())));
    }

    static AreaView toView(Area area) {
        return new AreaView(
                area.getId(),
                area.getMarket(),
                area.getName(),
                area.getTimeZone(),
                area.getStatus(),
                area.getPostcodes().stream().sorted().toList());
    }
}
