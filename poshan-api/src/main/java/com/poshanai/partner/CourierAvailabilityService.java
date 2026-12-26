package com.poshanai.partner;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.partner.internal.CourierSlots;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.servicearea.AreaView;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.DeliveryWindow;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Where and when a delivery partner works. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class CourierAvailabilityService {

    private final CourierSlots courierSlots;
    private final OrganisationAccessService organisationAccessService;
    private final PartnerEligibilityService partnerEligibilityService;
    private final CoverageService coverageService;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public List<CourierSlot> mine(AccountView caller, UUID organisationId) {
        requireCourier(organisationAccessService.requireMember(caller, organisationId));
        return courierSlots.of(organisationId);
    }

    @Transactional
    public List<CourierSlot> replace(AccountView caller, UUID organisationId, Set<CourierSlot> slots) {
        MyOrganisationView organisation = organisationAccessService.requireOwner(caller, organisationId);
        requireCourier(organisation);
        Set<UUID> known = coverageService.areasForPartners().stream()
                .filter(area -> area.market().equals(organisation.market()))
                .map(AreaView::id)
                .collect(Collectors.toSet());
        if (!slots.stream().map(CourierSlot::areaId).allMatch(known::contains)) {
            throw new InvalidInputException("You cannot work in at least one of these areas.");
        }
        courierSlots.replace(organisationId, slots);
        auditService.recordForOrganisation(
                AuditAction.COURIER_AVAILABILITY_CHANGED,
                caller.id(),
                organisationId,
                "organisation",
                organisationId,
                Map.of("slots", String.valueOf(slots.size())));
        return courierSlots.of(organisationId);
    }

    /** Approved delivery partners with insulated transport that work in this area and window on this service day. */
    @Transactional(readOnly = true)
    public List<UUID> availableFor(UUID areaId, DeliveryWindow window, LocalDate serviceDay) {
        return courierSlots.organisationsFor(new CourierSlot(areaId, window, serviceDay.getDayOfWeek())).stream()
                .filter(organisationId ->
                        partnerEligibilityService.mayDeliverChilled(organisationId, window.dayFor(serviceDay)))
                .toList();
    }

    /** Delivery partners of the area, whether or not they are free or approved. */
    @Transactional(readOnly = true)
    public List<UUID> inArea(UUID areaId) {
        return courierSlots.organisationsIn(areaId);
    }

    private static void requireCourier(MyOrganisationView organisation) {
        if (organisation.type() != OrganisationType.DELIVERY) {
            throw new BusinessRuleViolationException("Only a delivery partner has delivery times.");
        }
    }
}
