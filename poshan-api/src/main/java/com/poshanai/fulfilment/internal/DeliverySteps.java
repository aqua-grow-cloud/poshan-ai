package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.BoxStatus;
import com.poshanai.fulfilment.CaseKind;
import com.poshanai.fulfilment.OfferStatus;
import com.poshanai.fulfilment.RunStatus;
import com.poshanai.fulfilment.RunTakenBack;
import com.poshanai.ordering.MealReason;
import com.poshanai.partner.PartnerEligibilityService;
import com.poshanai.platform.Ids;
import com.poshanai.servicearea.WeekClock;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The timed steps of delivery, each in a transaction of its own. All of them can be repeated. */
@Service
@RequiredArgsConstructor
public class DeliverySteps {

    private static final Duration PICKUP_GRACE = Duration.ofMinutes(15);

    private final DeliveryRunRepository deliveryRunRepository;
    private final DeliveryOfferRepository deliveryOfferRepository;
    private final BoxRepository boxRepository;
    private final BoxMealRepository boxMealRepository;
    private final BatchRepository batchRepository;
    private final RunOffers runOffers;
    private final RunCases runCases;
    private final RunMeals runMeals;
    private final Withdrawals withdrawals;
    private final PartnerEligibilityService partnerEligibilityService;
    private final WeekClock weekClock;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    /** No answer counts as a no; the next partner is asked. */
    @Transactional
    public void expireOffers(UUID runId) {
        DeliveryRun run = locked(runId);
        deliveryOfferRepository.findByRunIdOrderBySentAt(runId).stream()
                .filter(offer -> offer.getStatus() == OfferStatus.OPEN
                        && !clock.instant().isBefore(offer.getRespondBy()))
                .forEach(offer -> offer.end(OfferStatus.EXPIRED, null));
        runOffers.next(run);
    }

    /** What is wrong with an open run at this moment. */
    @Transactional
    public void check(UUID runId) {
        DeliveryRun run = locked(runId);
        Instant now = clock.instant();
        switch (run.getStatus()) {
            case SUGGESTED, SEARCHING -> {
                if (run.getTakenOverFrom() != null && !now.isBefore(run.getWindowTo())) {
                    // Nobody took over from the driver who broke down, and the food is too warm by now.
                    withdrawals.giveUp(runMeals.mealsOf(runMeals.openStops(runId)), MealReason.DELIVERY_FAILED);
                } else if (runCases.isCritical(run)) {
                    runCases.noCourier(
                            run,
                            run.getStatus() == RunStatus.SUGGESTED
                                    ? "nobody has confirmed it, so no delivery partner was asked."
                                    : "nobody has accepted it yet.");
                }
            }
            case ACCEPTED -> {
                LocalDate day = run.getWindow().dayFor(run.getServiceDate());
                if (!partnerEligibilityService.mayDeliverChilled(run.getCourierId(), day)) {
                    takeBack(run, "Your approval is suspended, or a document is missing or has expired.");
                } else if (now.isAfter(run.getPickupAt().plus(PICKUP_GRACE))) {
                    runCases.open(
                            CaseKind.PICKUP_LATE,
                            run,
                            true,
                            run.getDriverName() + " has not collected them. Keep the boxes chilled.");
                }
            }
            case COLLECTED, EN_ROUTE -> {
                if (!now.isBefore(run.getWindowTo())) {
                    runCases.open(CaseKind.DELIVERY_LATE, run, true, "the delivery window is over.");
                }
            }
            case FINISHED, CANCELLED -> {}
        }
    }

    /** Looks for another partner; this one is told. */
    public void takeBack(DeliveryRun run, String reason) {
        UUID courierId = run.getCourierId();
        run.takeBack();
        runOffers.forgetScans(run);
        applicationEventPublisher.publishEvent(
                new RunTakenBack(Ids.newId(), courierId, run.getCode(), run.getPickupAt(), reason));
        runOffers.next(run);
    }

    /** A chilled box that is still in the kitchen when its window ends is not delivered any more (BR-29). */
    @Transactional
    public void giveUpBox(UUID boxId) {
        List<BoxMeal> meals = boxMealRepository.findByBoxIdInAndRemovedFalseOrderByCode(List.of(boxId));
        batchRepository.findAllForUpdate(
                meals.stream().map(BoxMeal::getBatchId).distinct().toList());
        Box box = boxRepository.findAllForUpdate(List.of(boxId)).getFirst();
        boolean inKitchen = box.getStatus() == BoxStatus.OPEN || box.getStatus() == BoxStatus.PACKED;
        if (inKitchen
                && !clock.instant()
                        .isBefore(weekClock
                                .windowTimes(box.getAreaId(), box.getWindow(), box.getServiceDate())
                                .to())) {
            withdrawals.giveUp(
                    meals.stream().map(BoxMeal::getCustomerMealId).toList(),
                    box.getStatus() == BoxStatus.OPEN ? MealReason.KITCHEN_FAILED : MealReason.NO_COURIER);
        }
    }

    private DeliveryRun locked(UUID runId) {
        return deliveryRunRepository.findAllForUpdate(List.of(runId)).getFirst();
    }
}
