package com.poshanai.fulfilment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.customer.AddressStore;
import com.poshanai.customer.AddressView;
import com.poshanai.fulfilment.internal.Box;
import com.poshanai.fulfilment.internal.BoxRepository;
import com.poshanai.fulfilment.internal.Deliveries;
import com.poshanai.fulfilment.internal.Delivery;
import com.poshanai.fulfilment.internal.DeliveryOffer;
import com.poshanai.fulfilment.internal.DeliveryOfferRepository;
import com.poshanai.fulfilment.internal.DeliveryRepository;
import com.poshanai.fulfilment.internal.DeliveryRun;
import com.poshanai.fulfilment.internal.DeliveryRunRepository;
import com.poshanai.fulfilment.internal.DeliverySteps;
import com.poshanai.fulfilment.internal.Pay;
import com.poshanai.fulfilment.internal.RunCases;
import com.poshanai.fulfilment.internal.RunLimits;
import com.poshanai.fulfilment.internal.RunMeals;
import com.poshanai.fulfilment.internal.RunOffers;
import com.poshanai.fulfilment.internal.RunViews;
import com.poshanai.identity.AccountView;
import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.OnTheWay;
import com.poshanai.partner.CourierAccess;
import com.poshanai.partner.CourierAccessService;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.KitchenView;
import com.poshanai.partner.OrganisationAccessService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.OperationNotAllowedException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.platform.UploadedFiles;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What a delivery partner does: answer offers, drive, hand over, and say what went wrong. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class DeliveryService {

    private static final int MAX_WRONG_CODES = 5;
    /** How wrong the clock of a phone may be. */
    private static final Duration CLOCK_DIFFERENCE = Duration.ofMinutes(5);

    private final CourierAccessService courierAccessService;
    private final OrganisationAccessService organisationAccessService;
    private final DeliveryRunRepository deliveryRunRepository;
    private final DeliveryRepository deliveryRepository;
    private final DeliveryOfferRepository deliveryOfferRepository;
    private final BoxRepository boxRepository;
    private final AddressStore addressStore;
    private final RunOffers runOffers;
    private final RunMeals runMeals;
    private final RunLimits runLimits;
    private final RunViews runViews;
    private final RunCases runCases;
    private final Deliveries deliveries;
    private final DeliverySteps deliverySteps;
    private final Pay pay;
    private final KitchenService kitchenService;
    private final MealProgressService mealProgressService;
    private final SettingsService settingsService;
    private final AuditService auditService;
    private final CoverageService coverageService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<OfferView> offers(AccountView caller, UUID courierId) {
        requireMayAccept(caller, courierId);
        return deliveryOfferRepository.findByCourierIdAndStatusOrderByRespondBy(courierId, OfferStatus.OPEN).stream()
                .filter(offer -> clock.instant().isBefore(offer.getRespondBy()))
                .map(this::toView)
                .toList();
    }

    /** @param driverId who drives, or null for the caller */
    @Transactional
    public RunView accept(AccountView caller, UUID courierId, UUID offerId, UUID driverId) {
        requireMayAccept(caller, courierId);
        UUID driver = driverId == null ? caller.id() : driverId;
        requireColleague(courierId, driver);
        DeliveryRun run = runOfOffer(caller, courierId, offerId);
        DeliveryOffer offer = deliveryOfferRepository.findById(offerId).orElseThrow();
        offer.requireAnswerable(clock.instant());
        offer.end(OfferStatus.ACCEPTED, null);
        runOffers.take(run, courierId, driver, offer.getPayCents());
        audit(AuditAction.RUN_ANSWERED, caller, courierId, run, Map.of("accepted", "true"));
        return runViews.of(run, caller.id());
    }

    /** Has no consequence for the partner; the next one is asked at once. */
    @Transactional
    public void reject(AccountView caller, UUID courierId, UUID offerId, String reason) {
        requireMayAccept(caller, courierId);
        DeliveryRun run = runOfOffer(caller, courierId, offerId);
        DeliveryOffer offer = deliveryOfferRepository.findById(offerId).orElseThrow();
        offer.requireAnswerable(clock.instant());
        offer.end(OfferStatus.REJECTED, reason == null ? null : reason.strip());
        runOffers.next(run);
        audit(AuditAction.RUN_ANSWERED, caller, courierId, run, Map.of("accepted", "false"));
    }

    /** A driver sees only their own runs; whoever plans for the company sees all, without addresses. */
    @Transactional(readOnly = true)
    public List<RunView> runs(AccountView caller, UUID courierId) {
        CourierAccess access = courierAccessService.requireAccess(caller, courierId);
        return deliveryRunRepository
                .findByCourierIdAndPickupAtAfterOrderByPickupAtAscIdAsc(
                        courierId, clock.instant().minus(Duration.ofDays(7)))
                .stream()
                .filter(run -> access.mayAcceptWork() || caller.id().equals(run.getDriverId()))
                .map(run -> runViews.of(run, caller.id()))
                .toList();
    }

    @Transactional
    public RunView changeDriver(AccountView caller, UUID courierId, UUID runId, UUID driverId) {
        requireMayAccept(caller, courierId);
        requireColleague(courierId, driverId);
        DeliveryRun run = ofCompany(caller, courierId, runId);
        runOffers.changeDriver(run, driverId);
        audit(AuditAction.RUN_CHANGED, caller, courierId, run, Map.of("driver", driverId.toString()));
        return runViews.of(run, caller.id());
    }

    /** The partner cannot come after all. The run goes back to the others. */
    @Transactional
    public void withdraw(AccountView caller, UUID courierId, UUID runId, String reason) {
        requireMayAccept(caller, courierId);
        DeliveryRun run = ofCompany(caller, courierId, runId);
        deliverySteps.takeBack(run, "You gave it back: " + reason.strip());
        audit(AuditAction.RUN_TAKEN_BACK, caller, courierId, run, Map.of("by", "PARTNER"));
    }

    /** The driver leaves. Customers see the first name, the expected time and their handover code. */
    @Transactional
    public RunView start(AccountView caller, UUID courierId, UUID runId) {
        DeliveryRun run = own(caller, courierId, runId);
        run.start(clock.instant());
        expect(run, runMeals.openStops(runId), true);
        audit(AuditAction.RUN_STARTED, caller, courierId, run, Map.of());
        return runViews.of(run, caller.id());
    }

    /** @param stopIds the stops that are still open, all of them, in the new order */
    @Transactional
    public RunView reorder(AccountView caller, UUID courierId, UUID runId, List<UUID> stopIds) {
        DeliveryRun run = own(caller, courierId, runId);
        List<Delivery> open = runMeals.openStops(runId);
        Map<UUID, Delivery> byId = open.stream().collect(Collectors.toMap(Delivery::getId, Function.identity()));
        if (stopIds.size() != open.size() || !Set.copyOf(stopIds).equals(byId.keySet())) {
            throw new InvalidInputException("Name every open stop exactly once.");
        }
        List<Integer> numbers = open.stream().map(Delivery::getStopNo).toList();
        for (int i = 0; i < stopIds.size(); i++) {
            byId.get(stopIds.get(i)).at(numbers.get(i));
        }
        if (run.getStatus() == RunStatus.EN_ROUTE) {
            expect(run, stopIds.stream().map(byId::get).toList(), false);
        }
        return runViews.of(run, caller.id());
    }

    @Transactional
    public RunView contacted(AccountView caller, UUID courierId, UUID runId, UUID stopId) {
        DeliveryRun run = own(caller, courierId, runId);
        stop(run, stopId).contacted(clock.instant());
        return runViews.of(run, caller.id());
    }

    /**
     * The box is at its door. Sent again after a lost connection it changes nothing. A wrong code is counted although
     * the call is refused, so that nobody can try all of them.
     */
    @Transactional(noRollbackFor = BusinessRuleViolationException.class)
    public RunView deliver(AccountView caller, UUID courierId, UUID runId, UUID stopId, ProofInput input) {
        DeliveryRun run = own(caller, courierId, runId);
        Delivery stop = stop(run, stopId);
        Box box = boxRepository.findById(stop.getBoxId()).orElseThrow();
        if (!box.getCode().equals(input.boxCode().strip().toUpperCase(Locale.ROOT))) {
            throw new BusinessRuleViolationException("Stop: this box is for another address.");
        }
        if (stop.getStatus() == DeliveryStatus.DELIVERED) {
            return runViews.of(run, caller.id());
        }
        stop.requireOnTheWay();
        DeliveryProof proof = proof(stop, box, input);
        Instant at = momentOf(run, input.at());
        stop.delivered(proof, caller.id(), at);
        List<UUID> meals = openMeals(stop);
        mealProgressService.delivered(meals);
        pay.delivered(run, stop, meals);
        deliveries.endIfDone(run);
        audit(AuditAction.BOX_DELIVERED, caller, courierId, run, Map.of("box", box.getCode(), "proof", proof.name()));
        return runViews.of(run, caller.id());
    }

    /** Only the customer's own absence is not refunded, and only after calling and waiting (BR-38). */
    @Transactional
    public RunView fail(AccountView caller, UUID courierId, UUID runId, UUID stopId, FailureInput input) {
        DeliveryRun run = own(caller, courierId, runId);
        Delivery stop = stop(run, stopId);
        if (stop.getStatus() == DeliveryStatus.FAILED) {
            return runViews.of(run, caller.id());
        }
        stop.requireOnTheWay();
        Box box = boxRepository.findById(stop.getBoxId()).orElseThrow();
        Instant at = momentOf(run, input.at());
        switch (input.reason()) {
            case CUSTOMER_ABSENT -> {
                requireWaited(run, stop, at);
                if (mayLeave(box)) {
                    throw new BusinessRuleViolationException(
                            "This customer allows you to leave the box. Leave it and take a photo.");
                }
            }
            case ADDRESS_NOT_FOUND -> requireWaited(run, stop, at);
            case DAMAGED -> {
                if (input.photo() == null) {
                    throw new InvalidInputException("Please take a photo of the damaged box.");
                }
            }
            case OTHER -> {}
        }
        if (input.photo() != null) {
            UploadedFiles.check(input.photoType(), input.photo());
            stop.attach(input.photoType(), input.photo());
        }
        List<UUID> meals = openMeals(stop);
        stop.failed(input.reason(), input.note().strip(), caller.id(), at);
        mealProgressService.failed(
                meals,
                input.reason() == DeliveryFailure.CUSTOMER_ABSENT
                        ? MealReason.CUSTOMER_ABSENT
                        : MealReason.DELIVERY_FAILED);
        deliveries.endIfDone(run);
        audit(
                AuditAction.BOX_NOT_DELIVERED,
                caller,
                courierId,
                run,
                Map.of("box", box.getCode(), "reason", input.reason().name()));
        return runViews.of(run, caller.id());
    }

    /** The driver cannot go on. A second one takes over the boxes that are left. */
    @Transactional
    public RunView breakDown(AccountView caller, UUID courierId, UUID runId, String note) {
        DeliveryRun run = own(caller, courierId, runId);
        if (run.getStatus() != RunStatus.COLLECTED && run.getStatus() != RunStatus.EN_ROUTE) {
            throw new BusinessRuleViolationException("You have not collected these boxes. Give the run back instead.");
        }
        List<Delivery> left = runMeals.openStops(runId);
        run.finish("Broken down: " + note.strip(), clock.instant());
        DeliveryRun next = deliveryRunRepository.save(run.followUp(true));
        for (int i = 0; i < left.size(); i++) {
            left.get(i).moveTo(next.getId(), i + 1);
        }
        next.search();
        runCases.open(
                CaseKind.COURIER_BREAKDOWN,
                next,
                true,
                run.getDriverName() + " cannot go on (" + note.strip() + "). The boxes are with the driver.");
        runOffers.next(next);
        audit(AuditAction.RUN_BROKEN_DOWN, caller, courierId, run, Map.of("boxes", String.valueOf(left.size())));
        return runViews.of(run, caller.id());
    }

    private DeliveryProof proof(Delivery stop, Box box, ProofInput input) {
        if (input.handoverCode() != null) {
            if (stop.getWrongCodes() >= MAX_WRONG_CODES) {
                throw new BusinessRuleViolationException("Too many wrong codes. Please call the operator.");
            }
            if (!stop.getHandoverCode().equals(input.handoverCode().strip())) {
                stop.wrongCode();
                throw new BusinessRuleViolationException("This is not the customer's code.");
            }
            return DeliveryProof.CODE;
        }
        if (input.photo() == null) {
            throw new InvalidInputException("Enter the customer's code, or take a photo if you may leave the box.");
        }
        if (!mayLeave(box)) {
            throw new BusinessRuleViolationException("This customer does not allow you to leave the box.");
        }
        UploadedFiles.check(input.photoType(), input.photo());
        stop.attach(input.photoType(), input.photo());
        return DeliveryProof.PHOTO;
    }

    private boolean mayLeave(Box box) {
        return addressStore
                .forWeek(box.getUserId(), box.getWeek())
                .filter(AddressView::unattendedAllowed)
                .isPresent();
    }

    private void requireWaited(DeliveryRun run, Delivery stop, Instant at) {
        int minutes =
                settingsService.number(BusinessParameter.DOOR_WAIT_MINUTES, run.getAreaId(), run.getServiceDate());
        if (stop.getContactedAt() == null) {
            throw new BusinessRuleViolationException("Call or message the customer first.");
        }
        if (at.isBefore(stop.getContactedAt().plus(Duration.ofMinutes(minutes)))) {
            throw new BusinessRuleViolationException(
                    "Please wait " + minutes + " minutes after you tried to reach them.");
        }
    }

    /** Without a connection the app sends what happened later, with the time at which it happened. */
    private Instant momentOf(DeliveryRun run, Instant at) {
        if (at == null) {
            return clock.instant();
        }
        Instant now = clock.instant();
        Instant start = run.getStartedAt();
        if (at.isAfter(now.plus(CLOCK_DIFFERENCE)) || at.isBefore(start.minus(CLOCK_DIFFERENCE))) {
            throw new InvalidInputException("This time is not within the run.");
        }
        if (at.isAfter(now)) {
            return now;
        }
        return at.isBefore(start) ? start : at;
    }

    private void expect(DeliveryRun run, List<Delivery> stops, boolean start) {
        Instant now = clock.instant();
        Instant next = now.isBefore(run.getWindowFrom()) ? run.getWindowFrom() : now;
        for (Delivery stop : stops) {
            next = next.plus(runLimits.perStop(run));
            if (start) {
                stop.start(next);
            } else {
                stop.expect(next);
            }
            mealProgressService.outForDelivery(
                    openMeals(stop),
                    new OnTheWay(
                            coverageService.marketOf(run.getAreaId()),
                            run.getDriverName(),
                            next,
                            stop.getHandoverCode()),
                    start);
        }
    }

    /** Without the meals of the box that were stopped on the way. */
    private List<UUID> openMeals(Delivery stop) {
        return mealProgressService.of(runMeals.mealsOf(List.of(stop))).stream()
                .filter(meal -> !meal.status().isFinal())
                .map(ConfirmedMeal::id)
                .toList();
    }

    private Delivery stop(DeliveryRun run, UUID stopId) {
        return deliveryRepository
                .findById(stopId)
                .filter(stop -> stop.getRunId().equals(run.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("This stop does not exist."));
    }

    private DeliveryRun runOfOffer(AccountView caller, UUID courierId, UUID offerId) {
        return deliveryOfferRepository
                .findRunId(offerId, courierId)
                .map(runId ->
                        deliveryRunRepository.findAllForUpdate(List.of(runId)).getFirst())
                .orElseThrow(() -> organisationAccessService.refused(caller, "offer", offerId));
    }

    private DeliveryRun ofCompany(AccountView caller, UUID courierId, UUID runId) {
        return deliveryRunRepository.findAllForUpdate(List.of(runId)).stream()
                .filter(run -> courierId.equals(run.getCourierId()))
                .findFirst()
                .orElseThrow(() -> organisationAccessService.refused(caller, "run", runId));
    }

    private DeliveryRun own(AccountView caller, UUID courierId, UUID runId) {
        courierAccessService.requireAccess(caller, courierId);
        DeliveryRun run = ofCompany(caller, courierId, runId);
        if (!caller.id().equals(run.getDriverId())) {
            throw organisationAccessService.refused(caller, "run", runId);
        }
        return run;
    }

    private void requireMayAccept(AccountView caller, UUID courierId) {
        if (!courierAccessService.requireAccess(caller, courierId).mayAcceptWork()) {
            throw new OperationNotAllowedException("The owner has not allowed you to answer offers.");
        }
    }

    private void requireColleague(UUID courierId, UUID driverId) {
        if (!courierAccessService.isMember(courierId, driverId)) {
            throw new BusinessRuleViolationException("This person does not work for you.");
        }
    }

    private OfferView toView(DeliveryOffer offer) {
        DeliveryRun run = deliveryRunRepository.findById(offer.getRunId()).orElseThrow();
        List<Delivery> stops = runMeals.openStops(run.getId());
        KitchenView kitchen = kitchenService.find(run.getKitchenId()).orElseThrow();
        return new OfferView(
                offer.getId(),
                kitchen.name(),
                RunViews.address(kitchen),
                stops.stream().map(Delivery::getPostcode).distinct().sorted().toList(),
                stops.size(),
                run.getPickupAt(),
                run.getWindowFrom(),
                run.getWindowTo(),
                offer.getPayCents(),
                offer.getPayCents() * stops.size(),
                offer.getRespondBy());
    }

    private void audit(
            AuditAction action, AccountView caller, UUID courierId, DeliveryRun run, Map<String, String> metadata) {
        auditService.recordForOrganisation(action, caller.id(), courierId, "delivery_run", run.getId(), metadata);
    }
}
