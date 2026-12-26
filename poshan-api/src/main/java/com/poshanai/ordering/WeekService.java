package com.poshanai.ordering;

import com.poshanai.customer.DietaryProfile;
import com.poshanai.customer.DietaryProfileService;
import com.poshanai.identity.AccountView;
import com.poshanai.offering.MealOffer;
import com.poshanai.offering.MealOfferService;
import com.poshanai.offering.PlanOfferService;
import com.poshanai.ordering.internal.CellPlanner;
import com.poshanai.ordering.internal.CustomerMeal;
import com.poshanai.ordering.internal.CustomerMealRepository;
import com.poshanai.ordering.internal.PaymentHold;
import com.poshanai.ordering.internal.ServiceWeek;
import com.poshanai.ordering.internal.ServiceWeekRepository;
import com.poshanai.ordering.internal.Subscription;
import com.poshanai.ordering.internal.SubscriptionRepository;
import com.poshanai.ordering.internal.WeekPlanner;
import com.poshanai.partner.KitchenService;
import com.poshanai.partner.OrganisationNames;
import com.poshanai.payment.ChargeService;
import com.poshanai.payment.MoneyLine;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.servicearea.WindowTimes;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The customer's week: what comes when and from whom, and changing it until the lock. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class WeekService {

    private final SubscriptionRepository subscriptionRepository;
    private final ServiceWeekRepository serviceWeekRepository;
    private final CustomerMealRepository customerMealRepository;
    private final CellPlanner cellPlanner;
    private final PlanOfferService planOfferService;
    private final MealOfferService mealOfferService;
    private final DietaryProfileService dietaryProfileService;
    private final KitchenService kitchenService;
    private final OrganisationNames organisationNames;
    private final ChargeService chargeService;
    private final WeekClock weekClock;
    private final PaymentHold paymentHold;
    private final CoverageService coverageService;
    private final Clock clock;

    /** One view per subscription that has this week; usually one, none when nothing is planned. */
    @Transactional(readOnly = true)
    public List<WeekView> week(AccountView caller, LocalDate monday) {
        return serviceWeekRepository.findByUserIdAndWeek(caller.id(), monday).stream()
                .filter(week -> week.isPrepaid() || !isUnpaidCheckout(week))
                .map(this::toView)
                .toList();
    }

    @Transactional
    public WeekView skip(AccountView caller, UUID mealId) {
        Change change = begin(caller, mealId);
        leaveOut(change.meal());
        return toView(change.week());
    }

    @Transactional
    public WeekView skipDay(AccountView caller, UUID mealId) {
        Change change = begin(caller, mealId);
        mealsOf(change.week()).stream()
                .filter(meal -> meal.getServiceDate().equals(change.meal().getServiceDate()))
                .forEach(WeekService::leaveOut);
        return toView(change.week());
    }

    @Transactional
    public WeekView undoSkip(AccountView caller, UUID mealId) {
        Change change = begin(caller, mealId);
        CustomerMeal meal = change.meal();
        if (meal.getReason() != MealReason.CUSTOMER || meal.getMealId() == null) {
            throw new BusinessRuleViolationException("You did not skip this meal, so it cannot be taken back.");
        }
        if (meal.getWindow() == null) {
            throw new BusinessRuleViolationException("None of your delivery times is early enough for this meal.");
        }
        MealOffer offer = mealOfferService
                .find(meal.getMealId(), meal.getServiceDate())
                .filter(found -> fits(found, change))
                .orElseThrow(() -> new BusinessRuleViolationException("This meal is not available any more."));
        if (change.week().isPrepaid()) {
            meal.takeBack();
            meal.useVersionOf(offer);
        } else {
            meal.plan(offer, meal.getWindow());
        }
        meal.markChosen(false);
        requireCovered(change.week());
        return toView(change.week());
    }

    /** Meals this one can be swapped for: those of the plan's cell that suit the customer. */
    @Transactional(readOnly = true)
    public List<MealOffer> swaps(AccountView caller, UUID mealId) {
        CustomerMeal meal = own(caller, mealId);
        ServiceWeek week =
                serviceWeekRepository.findById(meal.getServiceWeekId()).orElseThrow();
        return options(meal, week).stream()
                .filter(option -> !option.mealId().equals(meal.getMealId()))
                .toList();
    }

    @Transactional
    public WeekView swap(AccountView caller, UUID mealId, UUID wantedMealId) {
        Change change = begin(caller, mealId);
        MealOffer wanted = options(change.meal(), change.week()).stream()
                .filter(option -> option.mealId().equals(wantedMealId))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleViolationException("This meal cannot be chosen here."));
        change.meal().plan(wanted, change.meal().getWindow());
        change.meal().markChosen(true);
        requireCovered(change.week());
        return toView(change.week());
    }

    /** A meal, its open week, and the lock on the subscription that keeps the weekly run away meanwhile. */
    private record Change(CustomerMeal meal, ServiceWeek week, Subscription subscription) {}

    private Change begin(AccountView caller, UUID mealId) {
        UUID weekId = own(caller, mealId).getServiceWeekId();
        Subscription subscription = subscriptionRepository.lockByWeek(weekId).orElseThrow();
        ServiceWeek week = serviceWeekRepository.findById(weekId).orElseThrow();
        if (week.getStatus() != WeekStatus.OPEN || weekClock.isLocked(week.getAreaId(), week.getWeek())) {
            Instant lock = weekClock.lockOf(week.getAreaId(), week.getWeek());
            throw new BusinessRuleViolationException("This week has been fixed since "
                    + DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                            .withZone(weekClock.zoneOf(week.getAreaId()))
                            .format(lock)
                    + " and cannot be changed any more.");
        }
        if (!subscription.getStatus().isRunning()) {
            throw new BusinessRuleViolationException("This subscription is not active.");
        }
        return new Change(own(caller, mealId), week, subscription);
    }

    /** The first week is already paid. It can become cheaper, which is refunded at the lock, but not dearer. */
    private void requireCovered(ServiceWeek week) {
        if (week.isPrepaid()
                && total(mealsOf(week), week.getDeliveryFeeCents())
                        > chargeService.view(week.getChargeId()).amountCents()) {
            throw new BusinessRuleViolationException(
                    "This week is already paid. You can only change to meals that do not cost more.");
        }
    }

    private List<MealOffer> options(CustomerMeal meal, ServiceWeek week) {
        Subscription subscription =
                subscriptionRepository.findById(week.getSubscriptionId()).orElseThrow();
        DietaryProfile wishes = dietaryProfileService.of(week.getUserId());
        return planOfferService.weekOf(subscription.getPlanId(), week.getWeek()).stream()
                .flatMap(plan -> plan.cells().stream())
                .filter(cell ->
                        cell.weekday() == meal.getServiceDate().getDayOfWeek() && cell.category() == meal.getCategory())
                .map(cell -> cellPlanner.plan(
                        cell, meal.getServiceDate(), week.getAreaId(), subscription.getWindows(), wishes))
                .filter(cell -> cell.window() != null)
                .flatMap(cell -> cell.options().stream())
                .toList();
    }

    private boolean fits(MealOffer offer, Change change) {
        return cellPlanner.canServe(
                        offer,
                        change.meal().getServiceDate(),
                        change.week().getAreaId(),
                        dietaryProfileService.of(change.week().getUserId()))
                == null;
    }

    private static void leaveOut(CustomerMeal meal) {
        if (meal.getStatus() == MealStatus.SCHEDULED) {
            meal.leaveOut(MealReason.CUSTOMER);
            meal.markChosen(true);
        }
    }

    private CustomerMeal own(AccountView caller, UUID mealId) {
        return customerMealRepository
                .findById(mealId)
                .filter(meal -> meal.getUserId().equals(caller.id()))
                .orElseThrow(() -> new ResourceNotFoundException("This meal does not exist."));
    }

    private List<CustomerMeal> mealsOf(ServiceWeek week) {
        // The database sorts categories by their name, which puts dinner before lunch.
        return customerMealRepository
                .findByServiceWeekIdOrderByServiceDateAscCategoryAscPortionNoAsc(week.getId())
                .stream()
                .sorted(Comparator.comparing(CustomerMeal::getServiceDate)
                        .thenComparing(CustomerMeal::getCategory)
                        .thenComparing(CustomerMeal::getPortionNo))
                .toList();
    }

    private boolean isUnpaidCheckout(ServiceWeek week) {
        return subscriptionRepository
                .findById(week.getSubscriptionId())
                .map(subscription -> subscription.getStatus() == SubscriptionStatus.PENDING_PAYMENT
                        || week.getStatus() == WeekStatus.UNPAID
                                && mealsOf(week).isEmpty())
                .orElse(true);
    }

    private static int total(List<CustomerMeal> meals, int fee) {
        return WeekPlanner.bill(meals, fee).stream()
                .mapToInt(MoneyLine::amountCents)
                .sum();
    }

    private WeekView toView(ServiceWeek week) {
        List<CustomerMeal> meals = mealsOf(week);
        Set<UUID> kitchens = meals.stream()
                .map(CustomerMeal::getKitchenId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> kitchenNames = kitchenService.namesOf(kitchens);
        boolean open = week.getStatus() == WeekStatus.OPEN;
        Instant lock = weekClock.lockOf(week.getAreaId(), week.getWeek());
        List<WeekMealView> views = new ArrayList<>();
        int total = 0;
        Map<String, MealOffer> details = new HashMap<>();
        for (CustomerMeal meal : meals) {
            MealOffer offer = meal.getMealId() == null
                    ? null
                    : details.computeIfAbsent(
                            meal.getMealId() + "/" + meal.getRecipeVersionId(),
                            key -> mealOfferService.asSold(meal.getMealId(), meal.getRecipeVersionId()));
            // Until the lock, today's price counts, except in a week that is already paid.
            int price = open && !week.isPrepaid() && offer != null ? offer.priceCents() : meal.getPriceCents();
            total += meal.getStatus().isOrdered() ? price : 0;
            WindowTimes times = meal.getWindow() == null
                    ? null
                    : weekClock.windowTimes(week.getAreaId(), meal.getWindow(), meal.getServiceDate());
            boolean accepted = meal.getStatus() != MealStatus.SCHEDULED && meal.getStatus() != MealStatus.ASSIGNED;
            boolean onTheWay = meal.getStatus() == MealStatus.OUT_FOR_DELIVERY;
            views.add(new WeekMealView(
                    meal.getId(),
                    meal.getServiceDate(),
                    meal.getCategory(),
                    meal.getPortionNo(),
                    meal.getStatus(),
                    meal.getReason(),
                    meal.getName(),
                    price,
                    meal.getWindow(),
                    times == null ? null : times.from(),
                    times == null ? null : times.to(),
                    meal.getDeliveredAt(),
                    accepted && meal.getKitchenId() != null ? kitchenNames.get(meal.getKitchenId()) : null,
                    meal.getCourierId() == null ? null : organisationNames.of(meal.getCourierId()),
                    onTheWay ? meal.getDriver() : null,
                    onTheWay ? meal.getExpectedAt() : null,
                    onTheWay ? meal.getHandoverCode() : null,
                    meal.isChanged(),
                    offer));
        }
        int deliveries = (int) meals.stream()
                .filter(meal -> meal.getStatus().isOrdered())
                .map(meal -> meal.getServiceDate() + "/" + meal.getWindow())
                .distinct()
                .count();
        return new WeekView(
                week.getWeek(),
                coverageService.marketOf(week.getAreaId()),
                week.getStatus(),
                week.isPaidFor(),
                open && clock.instant().isBefore(lock),
                lock,
                paymentHold.holds(week) ? week.getChargeFrom() : null,
                deliveries * week.getDeliveryFeeCents(),
                total + deliveries * week.getDeliveryFeeCents(),
                views);
    }
}
