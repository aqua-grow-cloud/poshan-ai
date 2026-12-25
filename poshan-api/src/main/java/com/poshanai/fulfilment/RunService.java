package com.poshanai.fulfilment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.fulfilment.internal.BoxRepository;
import com.poshanai.fulfilment.internal.Deliveries;
import com.poshanai.fulfilment.internal.Delivery;
import com.poshanai.fulfilment.internal.DeliveryOffer;
import com.poshanai.fulfilment.internal.DeliveryOfferRepository;
import com.poshanai.fulfilment.internal.DeliveryRepository;
import com.poshanai.fulfilment.internal.DeliveryRun;
import com.poshanai.fulfilment.internal.DeliveryRunRepository;
import com.poshanai.fulfilment.internal.DeliverySteps;
import com.poshanai.fulfilment.internal.RunLimits;
import com.poshanai.fulfilment.internal.RunMeals;
import com.poshanai.fulfilment.internal.RunOffers;
import com.poshanai.fulfilment.internal.RunViews;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.ordering.ProblemPhoto;
import com.poshanai.partner.CourierAccessService;
import com.poshanai.partner.CourierAvailabilityService;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.OrganisationNames;
import com.poshanai.partner.OrganisationStaffService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The operator checks the suggested runs, changes them, and finds a partner where the system does not. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RunService {

    private final DeliveryRunRepository deliveryRunRepository;
    private final DeliveryRepository deliveryRepository;
    private final DeliveryOfferRepository deliveryOfferRepository;
    private final BoxRepository boxRepository;
    private final RunOffers runOffers;
    private final RunMeals runMeals;
    private final RunLimits runLimits;
    private final RunViews runViews;
    private final Deliveries deliveries;
    private final DeliverySteps deliverySteps;
    private final CourierAvailabilityService courierAvailabilityService;
    private final CourierAccessService courierAccessService;
    private final OrganisationStaffService organisationStaffService;
    private final OrganisationNames organisationNames;
    private final KitchenService kitchenService;
    private final StaffAccessService staffAccessService;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public List<OperatorRunView> overview(AccountView caller, UUID areaId, LocalDate week) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        return deliveryRunRepository.findByAreaIdAndWeekOrderByPickupAtAscIdAsc(areaId, week).stream()
                .map(this::toView)
                .toList();
    }

    /** Starts to look for a delivery partner. A run that does not fit its window has to be split first. */
    @Transactional
    public OperatorRunView confirm(AccountView caller, UUID runId) {
        DeliveryRun run = locked(caller, runId);
        if (isTooLong(run)) {
            throw new BusinessRuleViolationException("This run is too long for its window. Move some of its boxes to"
                    + " another run: at most " + runLimits.maxStops(run) + " fit.");
        }
        run.search();
        runOffers.next(run);
        audit(AuditAction.RUN_CONFIRMED, caller, run, Map.of());
        return toView(run);
    }

    /** @param targetRunId a run of the same kitchen and window, or null for a new one */
    @Transactional
    public OperatorRunView moveBox(AccountView caller, String boxCode, UUID targetRunId) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        Delivery stop = boxRepository
                .findByCode(boxCode.strip().toUpperCase(Locale.ROOT))
                .flatMap(box -> deliveryRepository.findByBoxIdIn(List.of(box.getId())).stream()
                        .findFirst())
                .orElseThrow(() -> new ResourceNotFoundException("This box is not in a run."));
        Map<UUID, DeliveryRun> runs = deliveryRunRepository
                .findAllForUpdate(Stream.of(stop.getRunId(), targetRunId)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(DeliveryRun::getId, Function.identity()));
        DeliveryRun from = runs.get(stop.getRunId());
        from.require(RunStatus.SUGGESTED);
        DeliveryRun to = targetRunId == null
                ? deliveryRunRepository.save(from.followUp(false))
                : Optional.ofNullable(runs.get(targetRunId)).orElseThrow(RunService::unknown);
        to.require(RunStatus.SUGGESTED);
        if (!to.getKitchenId().equals(from.getKitchenId())
                || !to.getServiceDate().equals(from.getServiceDate())
                || to.getWindow() != from.getWindow()) {
            throw new BusinessRuleViolationException("Both runs must have the same kitchen, day and window.");
        }
        stop.moveTo(to.getId(), nextStop(to));
        deliveries.endIfDone(from);
        audit(AuditAction.RUN_CHANGED, caller, to, Map.of("box", boxCode.strip()));
        return toView(to);
    }

    /** Everybody who delivers in this area, also outside their usual times. */
    @Transactional(readOnly = true)
    public List<CourierOption> couriers(AccountView caller, UUID runId) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        DeliveryRun run = deliveryRunRepository.findById(runId).orElseThrow(RunService::unknown);
        List<UUID> then =
                courierAvailabilityService.availableFor(run.getAreaId(), run.getWindow(), run.getServiceDate());
        return courierAvailabilityService.inArea(run.getAreaId()).stream()
                .map(id -> new CourierOption(
                        id, organisationNames.of(id), then.contains(id), runOffers.obstacles(run, id)))
                .toList();
    }

    /** Asks several partners at once; the first yes counts. */
    @Transactional
    public OperatorRunView offer(AccountView caller, UUID runId, Set<UUID> courierIds) {
        DeliveryRun run = locked(caller, runId);
        run.require(RunStatus.SEARCHING);
        Set<UUID> open = deliveryOfferRepository.findByRunIdOrderBySentAt(runId).stream()
                .filter(offer -> offer.getStatus() == OfferStatus.OPEN)
                .map(DeliveryOffer::getCourierId)
                .collect(Collectors.toSet());
        for (UUID courierId : courierIds) {
            requirePossible(run, courierId);
            if (!open.contains(courierId)) {
                runOffers.send(run, courierId);
            }
        }
        audit(AuditAction.RUN_OFFERED, caller, run, Map.of("partners", String.valueOf(courierIds.size())));
        return toView(run);
    }

    /** After a yes on the phone. The note says who agreed and when. */
    @Transactional
    public OperatorRunView assign(AccountView caller, UUID runId, UUID courierId, UUID driverId, String note) {
        DeliveryRun run = locked(caller, runId);
        run.require(RunStatus.SEARCHING);
        requirePossible(run, courierId);
        UUID driver =
                driverId == null ? organisationStaffService.ownersOf(courierId).getFirst() : driverId;
        if (!courierAccessService.isMember(courierId, driver)) {
            throw new BusinessRuleViolationException("This person does not work for the partner.");
        }
        runOffers.take(run, courierId, driver, runOffers.rate(run, courierId).orElseThrow());
        run.assignedBy(caller.id(), note.strip());
        audit(AuditAction.RUN_ASSIGNED, caller, run, Map.of("courier", courierId.toString()));
        return toView(run);
    }

    @Transactional
    public OperatorRunView takeBack(AccountView caller, UUID runId, String reason) {
        DeliveryRun run = locked(caller, runId);
        deliverySteps.takeBack(run, reason.strip());
        audit(AuditAction.RUN_TAKEN_BACK, caller, run, Map.of("by", "OPERATOR"));
        return toView(run);
    }

    @Transactional(readOnly = true)
    public ProblemPhoto photo(AccountView caller, UUID deliveryId) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        return deliveryRepository
                .findById(deliveryId)
                .filter(stop -> stop.getPhoto() != null)
                .map(stop -> new ProblemPhoto(stop.getPhotoType(), stop.getPhoto()))
                .orElseThrow(() -> new ResourceNotFoundException("There is no photo."));
    }

    private void requirePossible(DeliveryRun run, UUID courierId) {
        if (!courierAvailabilityService.inArea(run.getAreaId()).contains(courierId)) {
            throw new ResourceNotFoundException("This delivery partner does not work in this area.");
        }
        List<String> obstacles = runOffers.obstacles(run, courierId);
        if (!obstacles.isEmpty()) {
            throw new BusinessRuleViolationException(
                    organisationNames.of(courierId) + " " + String.join(", ", obstacles) + ".");
        }
    }

    private int nextStop(DeliveryRun run) {
        return deliveryRepository.findByRunIdOrderByStopNo(run.getId()).stream()
                        .mapToInt(Delivery::getStopNo)
                        .max()
                        .orElse(0)
                + 1;
    }

    private boolean isTooLong(DeliveryRun run) {
        return runMeals.openStops(run.getId()).size() > runLimits.maxStops(run);
    }

    private DeliveryRun locked(AccountView caller, UUID runId) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        return deliveryRunRepository.findAllForUpdate(List.of(runId)).stream()
                .findFirst()
                .orElseThrow(RunService::unknown);
    }

    private static ResourceNotFoundException unknown() {
        return new ResourceNotFoundException("This run does not exist.");
    }

    private OperatorRunView toView(DeliveryRun run) {
        return new OperatorRunView(
                run.getId(),
                run.getCode(),
                run.getStatus(),
                kitchenService.namesOf(List.of(run.getKitchenId())).get(run.getKitchenId()),
                run.getServiceDate(),
                run.getWindow(),
                run.getPickupAt(),
                runLimits
                        .perStop(run)
                        .multipliedBy(runMeals.openStops(run.getId()).size())
                        .toMinutes(),
                isTooLong(run),
                run.getCourierId() == null ? null : organisationNames.of(run.getCourierId()),
                run.getDriverName(),
                run.getAssignNote(),
                run.getNote(),
                runViews.stops(run, false),
                deliveryOfferRepository.findByRunIdOrderBySentAt(run.getId()).stream()
                        .map(offer -> new RunOfferView(
                                organisationNames.of(offer.getCourierId()),
                                offer.getStatus(),
                                offer.getSentAt(),
                                offer.getRespondBy(),
                                offer.getAnswer()))
                        .toList());
    }

    private void audit(AuditAction action, AccountView caller, DeliveryRun run, Map<String, String> metadata) {
        auditService.record(action, caller.id(), null, "delivery_run", run.getId(), metadata);
    }
}
