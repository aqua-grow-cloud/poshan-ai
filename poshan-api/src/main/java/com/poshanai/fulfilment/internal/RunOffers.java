package com.poshanai.fulfilment.internal;

import com.poshanai.fulfilment.OfferStatus;
import com.poshanai.fulfilment.RunOffered;
import com.poshanai.fulfilment.RunStatus;
import com.poshanai.identity.UserAccountService;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.partner.CourierAvailabilityService;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.PartnerEligibilityService;
import com.poshanai.payment.PartnerRateService;
import com.poshanai.payment.RateKind;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

/** Finds a delivery partner for a run: one after the other, until somebody says yes. */
@Component
@RequiredArgsConstructor
public class RunOffers {

    private final DeliveryRunRepository deliveryRunRepository;
    private final DeliveryOfferRepository deliveryOfferRepository;
    private final RunMeals runMeals;
    private final RunLimits runLimits;
    private final RunCases runCases;
    private final CourierAvailabilityService courierAvailabilityService;
    private final PartnerEligibilityService partnerEligibilityService;
    private final PartnerRateService partnerRateService;
    private final KitchenService kitchenService;
    private final MealProgressService mealProgressService;
    private final UserAccountService userAccountService;
    private final SettingsService settingsService;
    private final WeekClock weekClock;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    /** Asks the next partner that works at this time, has not been asked yet and has the fewest runs this week. */
    public void next(DeliveryRun run) {
        List<DeliveryOffer> before = deliveryOfferRepository.findByRunIdOrderBySentAt(run.getId());
        if (run.getStatus() != RunStatus.SEARCHING
                || before.stream().anyMatch(offer -> offer.getStatus() == OfferStatus.OPEN)) {
            return;
        }
        Set<UUID> asked = before.stream().map(DeliveryOffer::getCourierId).collect(Collectors.toSet());
        Optional<UUID> courier =
                courierAvailabilityService.availableFor(run.getAreaId(), run.getWindow(), run.getServiceDate()).stream()
                        .filter(candidate -> !asked.contains(candidate)
                                && obstacles(run, candidate).isEmpty())
                        .min(Comparator.<UUID>comparingInt(candidate ->
                                        deliveryRunRepository.countByCourierIdAndWeek(candidate, run.getWeek()))
                                .thenComparing(Comparator.naturalOrder()));
        if (courier.isEmpty() || !clock.instant().isBefore(respondBy(run))) {
            runCases.noCourier(run, "no delivery partner is left to ask.");
            return;
        }
        send(run, courier.get());
    }

    public void send(DeliveryRun run, UUID courierId) {
        run.require(RunStatus.SEARCHING);
        Instant now = clock.instant();
        Instant respondBy = respondBy(run);
        if (!now.isBefore(respondBy)) {
            throw new BusinessRuleViolationException("It is too late to deliver these boxes within their window.");
        }
        DeliveryOffer offer = deliveryOfferRepository.save(
                new DeliveryOffer(run.getId(), courierId, rate(run, courierId).orElseThrow(), now, respondBy));
        applicationEventPublisher.publishEvent(new RunOffered(
                offer.getId(),
                courierId,
                kitchenService.namesOf(List.of(run.getKitchenId())).get(run.getKitchenId()),
                run.getPickupAt(),
                runMeals.openStops(run.getId()).size(),
                respondBy));
    }

    /** Why this partner cannot take the run. Nobody can switch these rules off. */
    public List<String> obstacles(DeliveryRun run, UUID courierId) {
        List<String> obstacles = new ArrayList<>();
        if (!partnerEligibilityService.mayDeliverChilled(
                courierId, run.getWindow().dayFor(run.getServiceDate()))) {
            obstacles.add("is not approved, has no insulated transport, or a document is missing or expired");
        }
        if (rate(run, courierId).isEmpty()) {
            obstacles.add("has no agreed pay");
        }
        return obstacles;
    }

    /** Gives the run to a driver. All other offers for it end here. */
    public void take(DeliveryRun run, UUID courierId, UUID driverId, int payCents) {
        List<String> obstacles = obstacles(run, courierId);
        if (!obstacles.isEmpty()) {
            throw new BusinessRuleViolationException("This partner " + String.join(", ", obstacles) + ".");
        }
        requireFree(run, driverId);
        deliveryOfferRepository.findByRunIdOrderBySentAt(run.getId()).stream()
                .filter(offer -> offer.getStatus() == OfferStatus.OPEN)
                .forEach(offer -> offer.end(OfferStatus.WITHDRAWN, null));
        run.accept(courierId, driverId, firstName(driverId), payCents);
        // Writes at once: the database refuses a second run for the same driver and time.
        deliveryRunRepository.flush();
        mealProgressService.courierFound(runMeals.mealsOf(runMeals.openStops(run.getId())), courierId);
    }

    /** Another driver has to scan the boxes again. */
    public void forgetScans(DeliveryRun run) {
        runMeals.openStops(run.getId()).forEach(stop -> stop.moveTo(run.getId(), stop.getStopNo()));
    }

    public void changeDriver(DeliveryRun run, UUID driverId) {
        run.require(RunStatus.ACCEPTED);
        requireFree(run, driverId);
        run.drivenBy(driverId, firstName(driverId));
        deliveryRunRepository.flush();
    }

    public Optional<Integer> rate(DeliveryRun run, UUID courierId) {
        return partnerRateService.on(courierId, RateKind.BOX_DELIVERED, weekClock.today(run.getAreaId()));
    }

    private void requireFree(DeliveryRun run, UUID driverId) {
        if (deliveryRunRepository.findByDriverIdAndStatusIn(driverId, RunStatus.WITH_DRIVER).stream()
                .anyMatch(other -> !other.getId().equals(run.getId()) && other.overlaps(run))) {
            throw new BusinessRuleViolationException("This driver already has a run at that time.");
        }
    }

    private Instant respondBy(DeliveryRun run) {
        Instant now = clock.instant();
        Instant wanted = now.plus(Duration.ofMinutes(minutesToAnswer(run)));
        Instant latest = now.isBefore(run.getPickupAt())
                ? run.getPickupAt()
                : runLimits.latestStart(run, runMeals.openStops(run.getId()).size());
        return wanted.isBefore(latest) ? wanted : latest;
    }

    private int minutesToAnswer(DeliveryRun run) {
        return settingsService.number(
                BusinessParameter.COURIER_RESPONSE_MINUTES, run.getAreaId(), weekClock.today(run.getAreaId()));
    }

    private String firstName(UUID userId) {
        return userAccountService
                .displayNames(List.of(userId))
                .getOrDefault(userId, "")
                .strip()
                .split("\\s+")[0];
    }
}
