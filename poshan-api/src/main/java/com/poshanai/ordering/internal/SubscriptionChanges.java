package com.poshanai.ordering.internal;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.ordering.EndCause;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.MealStatus;
import com.poshanai.ordering.SubscriptionCancelled;
import com.poshanai.ordering.SubscriptionPaused;
import com.poshanai.ordering.SubscriptionResumed;
import com.poshanai.ordering.SubscriptionStatus;
import com.poshanai.ordering.WeekStatus;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Changes of a running contract, whoever starts them: the customer, a cancelled plan or a reported allergy. */
@Service
@RequiredArgsConstructor
public class SubscriptionChanges {

    private final SubscriptionRepository subscriptionRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final CustomerMealRepository customerMealRepository;
    private final WeekRelease weekRelease;
    private final MealProgressService mealProgressService;
    private final WeekClock weekClock;
    private final CoverageService coverageService;
    private final SettingsService settingsService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    @Transactional
    public void useMethod(UUID actor, UUID subscriptionId, String paymentMethod) {
        Subscription subscription = find(subscriptionId);
        subscription.useMethod(paymentMethod);
        if (subscription.getStatus() == SubscriptionStatus.PAST_DUE) {
            subscription.recover();
        }
        record(AuditAction.PAYMENT_METHOD_CHANGED, actor, subscription, Map.of());
    }

    /** @param until the first week that is served again */
    @Transactional
    public Subscription pause(UUID subscriptionId, LocalDate from, LocalDate until) {
        Subscription subscription = find(subscriptionId);
        UUID area = subscription.getAreaId();
        LocalDate firstOpen = weekClock.firstOpenWeek(area);
        if (from.getDayOfWeek() != DayOfWeek.MONDAY
                || until.getDayOfWeek() != DayOfWeek.MONDAY
                || !from.isBefore(until)) {
            throw new InvalidInputException("A pause goes from one Monday to a later one.");
        }
        if (from.isBefore(firstOpen)) {
            throw new BusinessRuleViolationException(
                    "The week before " + firstOpen + " is already fixed. A pause can start on " + firstOpen + ".");
        }
        int longest = settingsService.number(BusinessParameter.LONGEST_PAUSE_WEEKS, area, weekClock.today(area));
        if (until.isAfter(from.plusWeeks(longest))) {
            throw new BusinessRuleViolationException("A pause lasts at most " + longest + " weeks.");
        }
        subscription.pause(from, until);
        for (ServiceWeek week : weeksFrom(subscription, from)) {
            if (week.getWeek().isBefore(until)) {
                weekRelease.releaseOpen(week, "Paused week");
            }
        }
        record(
                AuditAction.SUBSCRIPTION_PAUSED,
                subscription.getUserId(),
                subscription,
                Map.of("from", from.toString(), "until", until.toString()));
        applicationEventPublisher.publishEvent(new SubscriptionPaused(
                Ids.newId(),
                subscription.getUserId(),
                coverageService.marketOf(area),
                from,
                until,
                weekClock.chargeOf(area, until)));
        return subscription;
    }

    @Transactional
    public Subscription resume(UUID subscriptionId) {
        Subscription subscription = find(subscriptionId);
        LocalDate week = weekClock.firstOpenWeek(subscription.getAreaId());
        subscription.resume(week);
        // A week that was paid and refunded for the pause stays cancelled, so the meals start after it.
        Set<LocalDate> cancelled = weeksFrom(subscription, week).stream()
                .filter(later -> later.getStatus() == WeekStatus.CANCELLED)
                .map(ServiceWeek::getWeek)
                .collect(Collectors.toSet());
        while (cancelled.contains(week)) {
            week = week.plusWeeks(1);
        }
        record(
                AuditAction.SUBSCRIPTION_RESUMED,
                subscription.getUserId(),
                subscription,
                Map.of("week", week.toString()));
        applicationEventPublisher.publishEvent(new SubscriptionResumed(
                Ids.newId(),
                subscription.getUserId(),
                coverageService.marketOf(subscription.getAreaId()),
                week,
                weekClock.chargeOf(subscription.getAreaId(), week)));
        return subscription;
    }

    /**
     * Ends the contract with the first week that was not locked when the cancellation arrived. A week that has been
     * locked since then, because somebody had to check the cancellation first, is taken back and refunded.
     */
    @Transactional
    public Subscription cancel(UUID subscriptionId, Instant receivedAt, EndCause cause) {
        Subscription subscription = find(subscriptionId);
        if (subscription.getStatus() == SubscriptionStatus.PENDING_PAYMENT) {
            throw new BusinessRuleViolationException("This order was never paid. It ends by itself within 30 minutes.");
        }
        if (subscription.getStatus() == SubscriptionStatus.ENDED) {
            throw new BusinessRuleViolationException("This subscription has already ended.");
        }
        LocalDate week = firstWeekOpenAt(subscription.getAreaId(), receivedAt);
        if (subscription.getEndWeek() != null && !subscription.getEndWeek().isAfter(week)) {
            return subscription;
        }
        endFrom(subscription, week, receivedAt, cause);
        return subscription;
    }

    /** The plan ends. Nobody is moved to another plan. */
    @Transactional
    public void planRetired(UUID subscriptionId, LocalDate from) {
        Subscription subscription = find(subscriptionId);
        boolean endsBefore =
                subscription.getEndWeek() != null && !subscription.getEndWeek().isAfter(from);
        if (subscription.getStatus() != SubscriptionStatus.ENDED
                && subscription.getStatus() != SubscriptionStatus.PENDING_PAYMENT
                && !endsBefore) {
            endFrom(subscription, from, clock.instant(), EndCause.PLAN_RETIRED);
        }
    }

    /** Somebody who eats these meals has an allergy: nothing more may reach them, not even what is already cooked. */
    @Transactional
    public void stopForAllergy(UUID subscriptionId) {
        Subscription subscription = find(subscriptionId);
        if (subscription.getStatus() == SubscriptionStatus.ENDED) {
            return;
        }
        LocalDate thisWeek = WeekClock.mondayOf(weekClock.today(subscription.getAreaId()));
        for (ServiceWeek week : serviceWeekRepository.findBySubscriptionIdOrderByWeek(subscriptionId)) {
            weekRelease.releaseOpen(week, "Ended because of an allergy");
            if (week.getStatus() == WeekStatus.PAID) {
                mealProgressService.cancel(unfinishedMealsOf(week), MealReason.SAFETY);
            }
        }
        endFrom(subscription, thisWeek, clock.instant(), EndCause.ALLERGY);
        subscription.end(clock.instant());
    }

    private void endFrom(Subscription subscription, LocalDate week, Instant receivedAt, EndCause cause) {
        subscription.cancelFrom(week);
        for (ServiceWeek later : weeksFrom(subscription, week)) {
            weekRelease.releaseOpen(later, "Cancelled week");
            if (later.getStatus() == WeekStatus.PAID && cause == EndCause.CUSTOMER) {
                mealProgressService.cancel(unfinishedMealsOf(later), MealReason.ENDED);
            }
        }
        record(
                AuditAction.SUBSCRIPTION_CANCELLED,
                cause == EndCause.CUSTOMER ? subscription.getUserId() : null,
                subscription,
                Map.of("endWeek", week.toString(), "cause", cause.name()));
        applicationEventPublisher.publishEvent(new SubscriptionCancelled(
                Ids.newId(),
                subscription.getUserId(),
                coverageService.marketOf(subscription.getAreaId()),
                subscription.getContractNo(),
                receivedAt,
                week,
                cause));
    }

    private Set<UUID> unfinishedMealsOf(ServiceWeek week) {
        return customerMealRepository
                .findByServiceWeekIdOrderByServiceDateAscCategoryAscPortionNoAsc(week.getId())
                .stream()
                .filter(meal -> meal.getStatus() != MealStatus.SKIPPED
                        && !meal.getStatus().isFinal())
                .map(CustomerMeal::getId)
                .collect(Collectors.toSet());
    }

    private LocalDate firstWeekOpenAt(UUID areaId, Instant moment) {
        LocalDate week = WeekClock.mondayOf(LocalDate.ofInstant(moment, weekClock.zoneOf(areaId)))
                .plusWeeks(1);
        while (!moment.isBefore(weekClock.lockOf(areaId, week))) {
            week = week.plusWeeks(1);
        }
        return week;
    }

    private List<ServiceWeek> weeksFrom(Subscription subscription, LocalDate from) {
        return serviceWeekRepository.findBySubscriptionIdOrderByWeek(subscription.getId()).stream()
                .filter(week -> !week.getWeek().isBefore(from))
                .toList();
    }

    private Subscription find(UUID subscriptionId) {
        return subscriptionRepository
                .findByIdForUpdate(subscriptionId)
                .orElseThrow(() -> new ResourceNotFoundException("This subscription does not exist."));
    }

    private void record(AuditAction action, UUID actor, Subscription subscription, Map<String, String> metadata) {
        auditService.record(action, actor, subscription.getUserId(), "subscription", subscription.getId(), metadata);
    }
}
