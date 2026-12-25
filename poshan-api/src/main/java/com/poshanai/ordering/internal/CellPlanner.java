package com.poshanai.ordering.internal;

import com.poshanai.customer.DietaryProfile;
import com.poshanai.offering.MealCategory;
import com.poshanai.offering.MealOffer;
import com.poshanai.offering.MealOfferService;
import com.poshanai.offering.PlanCell;
import com.poshanai.ordering.MealReason;
import com.poshanai.servicearea.DeliveryWindow;
import com.poshanai.servicearea.WeekClock;
import com.poshanai.settings.SettingsService;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Decides what a customer gets on one day in one category: the planned meal, a swap that suits them, or nothing. */
@Component
@RequiredArgsConstructor
public class CellPlanner {

    private final MealOfferService mealOfferService;
    private final SettingsService settingsService;
    private final WeekClock weekClock;

    /**
     * @param meal null when nothing can be served
     * @param problem why the planned meal cannot be served; also set when a swap took its place
     * @param options every meal of this cell that could be served, the planned one included
     */
    public record Cell(MealOffer meal, DeliveryWindow window, MealReason problem, List<MealOffer> options) {}

    public Cell plan(PlanCell cell, LocalDate date, UUID areaId, Set<DeliveryWindow> windows, DietaryProfile wishes) {
        DeliveryWindow window = windowFor(cell.category(), date, areaId, windows);
        Map<UUID, MealOffer> meals = mealOfferService.findAll(cell.mealIds(), date);
        List<MealOffer> options = cell.mealIds().stream()
                .map(meals::get)
                .filter(meal -> canServe(meal, date, areaId, wishes) == null)
                .toList();
        if (window == null) {
            return new Cell(null, null, MealReason.NO_WINDOW, options);
        }
        MealReason problem = canServe(meals.get(cell.mealIds().getFirst()), date, areaId, wishes);
        return new Cell(options.isEmpty() ? null : options.getFirst(), window, problem, options);
    }

    /** Null when it can be served, else the reason why not. */
    public MealReason canServe(MealOffer meal, LocalDate date, UUID areaId, DietaryProfile wishes) {
        if (!meal.sellable() || !mealOfferService.canBeCookedIn(meal, areaId, date)) {
            return MealReason.NOT_AVAILABLE;
        }
        return meal.suits(wishes.diet(), wishes.excludedIds()) ? null : MealReason.WISHES;
    }

    /** The latest chosen window that ends no later than the meal is eaten (BR-42), or null. */
    public DeliveryWindow windowFor(MealCategory category, LocalDate date, UUID areaId, Set<DeliveryWindow> windows) {
        LocalDate decidedIn = WeekClock.mondayOf(date).minusWeeks(1);
        Instant eaten = date.atTime(settingsService.time(category.time(), areaId, decidedIn))
                .atZone(weekClock.zoneOf(areaId))
                .toInstant();
        return windows.stream()
                .filter(window ->
                        !weekClock.windowTimes(areaId, window, date).to().isAfter(eaten))
                .max(Comparator.comparing(
                        window -> weekClock.windowTimes(areaId, window, date).to()))
                .orElse(null);
    }
}
