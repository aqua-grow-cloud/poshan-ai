package com.poshanai.ordering.internal;

import com.poshanai.customer.AddressStore;
import com.poshanai.customer.DietaryProfile;
import com.poshanai.customer.DietaryProfileService;
import com.poshanai.offering.MealCategory;
import com.poshanai.offering.MealOffer;
import com.poshanai.offering.MealOfferService;
import com.poshanai.offering.PlanCell;
import com.poshanai.offering.PlanOfferService;
import com.poshanai.offering.PlanWeek;
import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.MealStatus;
import com.poshanai.ordering.WeekStatus;
import com.poshanai.payment.MoneyLine;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.settings.BusinessParameter;
import com.poshanai.settings.SettingsService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Fills the weeks of a subscription with meals. Safe to repeat: it creates only what is missing. */
@Component
@RequiredArgsConstructor
public class WeekPlanner {

    private final ServiceWeekRepository serviceWeekRepository;
    private final CustomerMealRepository customerMealRepository;
    private final PlanOfferService planOfferService;
    private final MealOfferService mealOfferService;
    private final CellPlanner cellPlanner;
    private final DietaryProfileService dietaryProfileService;
    private final AddressStore addressStore;
    private final CoverageService coverageService;
    private final SettingsService settingsService;

    /** The week with its meals; creates it when it does not exist yet. */
    public ServiceWeek plan(Subscription subscription, LocalDate monday) {
        ServiceWeek week = serviceWeekRepository
                .findBySubscriptionIdAndWeek(subscription.getId(), monday)
                .orElseGet(() -> serviceWeekRepository.save(
                        new ServiceWeek(subscription, monday, deliveryFee(subscription.getAreaId(), monday))));
        refresh(subscription, week);
        return week;
    }

    /** Brings an open week up to date with the plan, the prices, the customer's wishes and their address. */
    public void refresh(Subscription subscription, ServiceWeek week) {
        if (week.getStatus() != WeekStatus.OPEN) {
            return;
        }
        boolean deliverable = useAddress(subscription, week);
        DietaryProfile wishes = dietaryProfileService.of(subscription.getUserId());
        Optional<PlanWeek> plan = planOfferService.weekOf(subscription.getPlanId(), week.getWeek());
        Map<String, CustomerMeal> existing =
                customerMealRepository
                        .findByServiceWeekIdOrderByServiceDateAscCategoryAscPortionNoAsc(week.getId())
                        .stream()
                        .collect(Collectors.toMap(WeekPlanner::place, Function.identity()));
        for (PlanCell cell : plan.map(PlanWeek::cells).orElse(List.of())) {
            if (!subscription.getDays().contains(cell.weekday())
                    || !subscription.getCategories().contains(cell.category())) {
                continue;
            }
            LocalDate date = week.getWeek().with(TemporalAdjusters.nextOrSame(cell.weekday()));
            CellPlanner.Cell planned =
                    cellPlanner.plan(cell, date, week.getAreaId(), subscription.getWindows(), wishes);
            for (int portion = 1; portion <= subscription.getPortions(); portion++) {
                CustomerMeal fresh = new CustomerMeal(week, date, cell.category(), portion);
                CustomerMeal meal = existing.getOrDefault(place(fresh), fresh);
                if (meal == fresh) {
                    apply(meal, planned);
                } else {
                    update(meal, planned, week, wishes);
                }
                if (!deliverable && meal.getStatus() == MealStatus.SCHEDULED) {
                    meal.leaveOut(MealReason.NO_ADDRESS);
                }
                customerMealRepository.save(meal);
            }
        }
    }

    public int deliveryFee(UUID areaId, LocalDate monday) {
        return settingsService.number(BusinessParameter.DELIVERY_FEE_CENTS, areaId, monday.minusWeeks(1));
    }

    /** What the meals cost, with a fee for every delivery they need. */
    public static List<MoneyLine> bill(Collection<CustomerMeal> meals, int feePerDelivery) {
        List<CustomerMeal> ordered =
                meals.stream().filter(meal -> meal.getStatus().isOrdered()).toList();
        List<MoneyLine> lines = new ArrayList<>();
        ordered.forEach(meal -> lines.add(new MoneyLine(
                meal.getName() + ", " + meal.getServiceDate() + ", " + inWords(meal.getCategory()),
                meal.getPriceCents(),
                meal.getTaxPercent())));
        long deliveries = ordered.stream()
                .map(meal -> meal.getServiceDate() + "/" + meal.getWindow())
                .distinct()
                .count();
        if (deliveries > 0 && feePerDelivery > 0) {
            lines.add(new MoneyLine(
                    "Delivery, " + deliveries + " times", (int) deliveries * feePerDelivery, feeTax(ordered)));
        }
        return lines;
    }

    private static String inWords(MealCategory category) {
        return category.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /**
     * Delivery is part of selling the food, so it carries the food's tax rate, the highest one if they differ.
     * To be confirmed by a tax adviser before going live.
     */
    public static BigDecimal feeTax(Collection<CustomerMeal> meals) {
        return meals.stream()
                .map(CustomerMeal::getTaxPercent)
                .max(Comparator.naturalOrder())
                .orElse(BigDecimal.ZERO);
    }

    private void apply(CustomerMeal meal, CellPlanner.Cell planned) {
        if (planned.meal() == null) {
            meal.leaveOut(planned.problem());
        } else {
            meal.plan(planned.meal(), planned.window());
        }
    }

    private void update(CustomerMeal meal, CellPlanner.Cell planned, ServiceWeek week, DietaryProfile wishes) {
        if (meal.getReason() == MealReason.CUSTOMER) {
            return;
        }
        MealOffer current = meal.getMealId() == null
                ? null
                : mealOfferService.find(meal.getMealId(), meal.getServiceDate()).orElse(null);
        boolean fits = current != null
                && planned.window() != null
                && cellPlanner.canServe(current, meal.getServiceDate(), week.getAreaId(), wishes) == null;
        if (week.isPrepaid()) {
            // Paid at a fixed price. A meal that is no longer possible drops out, and the lock refunds it.
            if (!fits) {
                meal.leaveOut(
                        planned.window() == null ? MealReason.NO_WINDOW : reasonAgainst(current, meal, week, wishes));
            } else {
                meal.takeBack();
                meal.useVersionOf(current);
            }
            return;
        }
        if (meal.isChosen() && fits) {
            meal.plan(current, planned.window());
        } else {
            meal.markChosen(false);
            apply(meal, planned);
        }
    }

    private MealReason reasonAgainst(MealOffer current, CustomerMeal meal, ServiceWeek week, DietaryProfile wishes) {
        return current == null
                ? MealReason.NOT_AVAILABLE
                : cellPlanner.canServe(current, meal.getServiceDate(), week.getAreaId(), wishes);
    }

    /** Follows the address of that week, but never into another country: the plan is sold and paid in this one. */
    private boolean useAddress(Subscription subscription, ServiceWeek week) {
        Optional<UUID> area = addressStore
                .forWeek(subscription.getUserId(), week.getWeek())
                .filter(address -> address.verified() && address.covered())
                .filter(address -> address.market().equals(coverageService.marketOf(subscription.getAreaId())))
                .flatMap(address -> coverageService.areaOf(address.market(), address.postcode()));
        area.ifPresent(id -> {
            week.deliverIn(id);
            subscription.moveTo(id);
        });
        return area.isPresent();
    }

    private static String place(CustomerMeal meal) {
        return meal.getServiceDate() + "/" + meal.getCategory() + "/" + meal.getPortionNo();
    }
}
