package com.poshanai.servicearea;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.internal.Area;
import com.poshanai.servicearea.internal.AreaRepository;
import com.poshanai.servicearea.internal.OpeningRequests;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Setting up areas and opening them for customers. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class AreaAdministrationService {

    private static final Pattern POSTCODE = Pattern.compile("\\d{5}");

    private final AreaRepository areaRepository;
    private final OpeningRequests openingRequests;
    private final AreaReadiness areaReadiness;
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
    public AreaView create(AccountView caller, String name, String timeZone, Set<String> postcodes) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        if (!ZoneId.getAvailableZoneIds().contains(timeZone)) {
            throw new InvalidInputException("This time zone does not exist.");
        }
        requireFree(postcodes, null);
        Area area = areaRepository.save(new Area(name.strip(), ZoneId.of(timeZone), postcodes, clock.instant()));
        record(AuditAction.AREA_CREATED, caller, area);
        return toView(area);
    }

    @Transactional
    public AreaView changePostcodes(AccountView caller, UUID areaId, Set<String> postcodes) {
        staffAccessService.require(caller, StaffPermission.CONFIGURATION);
        Area area = find(areaId);
        requireFree(postcodes, areaId);
        area.replacePostcodes(postcodes, clock.instant());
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

    private void requireFree(Set<String> postcodes, UUID ownAreaId) {
        if (postcodes.isEmpty()
                || !postcodes.stream().allMatch(code -> POSTCODE.matcher(code).matches())) {
            throw new InvalidInputException("An area needs postcodes of five digits.");
        }
        areaRepository.findByPostcodes(postcodes).stream()
                .filter(area -> !area.getId().equals(ownAreaId))
                .findFirst()
                .ifPresent(area -> {
                    throw new BusinessRuleViolationException(
                            "At least one postcode already belongs to " + area.getName() + ".");
                });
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
                area.getName(),
                area.getTimeZone(),
                area.getStatus(),
                area.getPostcodes().stream().sorted().toList());
    }
}
