package com.poshanai.fulfilment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.fulfilment.internal.Batch;
import com.poshanai.fulfilment.internal.Box;
import com.poshanai.fulfilment.internal.BoxRepository;
import com.poshanai.fulfilment.internal.Delivery;
import com.poshanai.fulfilment.internal.DeliveryRepository;
import com.poshanai.fulfilment.internal.DeliveryRun;
import com.poshanai.fulfilment.internal.DeliveryRunRepository;
import com.poshanai.fulfilment.internal.Handover;
import com.poshanai.fulfilment.internal.RunViews;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.partner.CourierAccessService;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.OrganisationAccessService;
import com.poshanai.partner.OrganisationNames;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.platform.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Food changes hands: both sides scan every box and confirm. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class HandoverService {

    private final KitchenService kitchenService;
    private final CourierAccessService courierAccessService;
    private final OrganisationAccessService organisationAccessService;
    private final OrganisationNames organisationNames;
    private final UserAccountService userAccountService;
    private final DeliveryRunRepository deliveryRunRepository;
    private final DeliveryRepository deliveryRepository;
    private final BoxRepository boxRepository;
    private final Handover handover;
    private final RunViews runViews;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public HandoverView view(AccountView caller, UUID kitchenId, String runCode) {
        kitchenService.requireAccess(caller, kitchenId);
        return toView(find(kitchenId, runCode));
    }

    /** The kitchen gives a box out. One of another run is refused. */
    @Transactional
    public HandoverView giveOut(AccountView caller, UUID kitchenId, String runCode, String boxCode) {
        requireMayHandOver(caller, kitchenId);
        Handover.Locked locked = handover.lock(find(kitchenId, runCode).getId());
        Box box = boxOf(locked, boxCode);
        box.require(BoxStatus.PACKED);
        if (box.isNeedsCheck()) {
            throw new BusinessRuleViolationException(
                    "A meal in this box was stopped. Take it out and confirm that first.");
        }
        locked.meals().stream()
                .filter(meal -> meal.getBoxId().equals(box.getId()))
                .map(meal -> locked.batches().get(meal.getBatchId()))
                .forEach(Batch::requireFree);
        stopOf(box).scannedByKitchen(clock.instant());
        locked.run().scansChanged();
        return toView(locked.run());
    }

    @Transactional
    public HandoverView confirmByKitchen(
            AccountView caller, UUID kitchenId, String runCode, int boxes, BigDecimal celsius) {
        requireMayHandOver(caller, kitchenId);
        Handover.Locked locked = handover.lock(find(kitchenId, runCode).getId());
        requireCount(locked.run(), boxes);
        handover.requireCold(locked, celsius);
        locked.run().confirmedByKitchen(caller.id(), celsius, clock.instant());
        completeIfBoth(caller, locked);
        return toView(locked.run());
    }

    /** The driver takes a box. */
    @Transactional
    public RunView take(AccountView caller, UUID courierId, UUID runId, String boxCode) {
        Handover.Locked locked = handover.lock(own(caller, courierId, runId).getId());
        locked.run().require(RunStatus.ACCEPTED);
        stopOf(boxOf(locked, boxCode)).scannedByDriver(clock.instant());
        locked.run().scansChanged();
        return runViews.of(locked.run(), caller.id());
    }

    @Transactional
    public RunView confirmByDriver(AccountView caller, UUID courierId, UUID runId, int boxes, boolean goodCondition) {
        Handover.Locked locked = handover.lock(own(caller, courierId, runId).getId());
        if (!goodCondition) {
            throw new BusinessRuleViolationException(
                    "Do not take boxes that are open, wet or warm. Ask the kitchen to replace them.");
        }
        requireCount(locked.run(), boxes);
        locked.run().confirmedByDriver(caller.id(), clock.instant());
        completeIfBoth(caller, locked);
        return runViews.of(locked.run(), caller.id());
    }

    private void completeIfBoth(AccountView caller, Handover.Locked locked) {
        DeliveryRun run = locked.run();
        boolean kitchenDone = run.getKitchenConfirmedAt() != null || run.getTakenOverFrom() != null;
        if (!kitchenDone || run.getDriverConfirmedAt() == null) {
            return;
        }
        handover.complete(locked);
        auditService.recordForOrganisation(
                AuditAction.RUN_HANDED_OVER,
                caller.id(),
                run.getCourierId(),
                "delivery_run",
                run.getId(),
                Map.of("boxes", String.valueOf(run.getBoxesHandedOver())));
    }

    private void requireCount(DeliveryRun run, int boxes) {
        int scanned = handover.scanned(run).size();
        if (scanned != boxes) {
            throw new BusinessRuleViolationException(scanned + " boxes were scanned, but you counted " + boxes + ".");
        }
    }

    private Box boxOf(Handover.Locked locked, String boxCode) {
        String code = boxCode.strip().toUpperCase(Locale.ROOT);
        return locked.boxes().values().stream()
                .filter(box -> box.getCode().equals(code))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleViolationException("Stop: this box does not belong to this run."));
    }

    private Delivery stopOf(Box box) {
        return deliveryRepository.findByBoxIdIn(List.of(box.getId())).getFirst();
    }

    private void requireMayHandOver(AccountView caller, UUID kitchenId) {
        if (!kitchenService.requireAccess(caller, kitchenId).mayHandleFood()) {
            throw new OperationNotAllowedException("Please confirm your hygiene instruction first.");
        }
    }

    /** Only the driver collects. A colleague of the same company gets the same answer as a stranger. */
    private DeliveryRun own(AccountView caller, UUID courierId, UUID runId) {
        courierAccessService.requireAccess(caller, courierId);
        return deliveryRunRepository
                .findById(runId)
                .filter(run ->
                        courierId.equals(run.getCourierId()) && caller.id().equals(run.getDriverId()))
                .orElseThrow(() -> organisationAccessService.refused(caller, "run", runId));
    }

    private DeliveryRun find(UUID kitchenId, String runCode) {
        return deliveryRunRepository
                .findByCodeAndKitchenId(runCode.strip().toUpperCase(Locale.ROOT), kitchenId)
                .filter(run -> run.getCourierId() != null && run.getTakenOverFrom() == null)
                .orElseThrow(() -> new ResourceNotFoundException("No driver has this run."));
    }

    private HandoverView toView(DeliveryRun run) {
        List<Delivery> stops = deliveryRepository.findByRunIdOrderByStopNo(run.getId()).stream()
                .filter(stop -> stop.getStatus() != DeliveryStatus.CANCELLED)
                .toList();
        Map<UUID, Box> boxes = boxRepository
                .findByIdIn(stops.stream().map(Delivery::getBoxId).toList())
                .stream()
                .collect(Collectors.toMap(Box::getId, Function.identity()));
        Map<UUID, String> names =
                userAccountService.displayNames(Stream.of(run.getKitchenConfirmedBy(), run.getDriverConfirmedBy())
                        .filter(Objects::nonNull)
                        .toList());
        return new HandoverView(
                run.getCode(),
                run.getStatus(),
                organisationNames.of(run.getCourierId()),
                run.getDriverName(),
                run.getPickupAt(),
                stops.size(),
                stops.stream()
                        .map(stop -> new HandoverBox(
                                boxes.get(stop.getBoxId()).getCode(),
                                boxes.get(stop.getBoxId()).getStatus(),
                                stop.getKitchenScannedAt() != null,
                                stop.getDriverScannedAt() != null))
                        .toList(),
                run.getKitchenConfirmedBy() == null ? null : names.get(run.getKitchenConfirmedBy()),
                run.getKitchenConfirmedAt(),
                run.getDriverConfirmedBy() == null ? null : names.get(run.getDriverConfirmedBy()),
                run.getDriverConfirmedAt(),
                run.getBoxesHandedOver(),
                run.getHandoverCelsius());
    }
}
