package com.poshanai.fulfilment.internal;

import com.poshanai.catalogue.DietTag;
import com.poshanai.offering.MealCategory;
import com.poshanai.offering.MealOffer;
import com.poshanai.partner.KitchenView;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.Getter;

/** One kitchen on one production day: what it can cook and how much room is left. */
@Getter
public class KitchenLoad {

    private final KitchenView kitchen;
    private final KitchenSetup setup;
    private final boolean mayWork;
    private final boolean payAgreed;
    private final int usable;
    private final int bufferPercent;
    private final LocalDate day;
    private final Map<MealCategory, Integer> used;

    KitchenLoad(
            KitchenView kitchen,
            KitchenSetup setup,
            boolean mayWork,
            boolean payAgreed,
            int bufferPercent,
            LocalDate day,
            Map<MealCategory, Integer> used) {
        this.kitchen = kitchen;
        this.setup = setup;
        this.mayWork = mayWork;
        this.payAgreed = payAgreed;
        this.bufferPercent = bufferPercent;
        this.day = day;
        this.used = new EnumMap<>(MealCategory.class);
        this.used.putAll(used);
        this.usable = setup == null ? 0 : withoutBuffer(setup.portionsOn(day));
    }

    public int free() {
        return usable - used.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** The hard rules a kitchen breaks for this meal, in words. Nobody can switch them off (BR-18). */
    public List<String> brokenRules(MealOffer meal) {
        List<String> broken = new ArrayList<>();
        if (!mayWork) {
            broken.add("is not approved, or a document is missing or expired on that day");
        }
        if (!payAgreed) {
            broken.add("has no agreed pay");
        }
        if (!meal.kitchenIds().contains(kitchen.id())) {
            broken.add("is not one of the kitchens for this meal");
        }
        if (setup == null) {
            broken.add("has not entered what it can cook");
            return broken;
        }
        if (setup.limitOf(meal.category()).filter(limit -> limit == 0).isPresent()) {
            broken.add("does not cook " + meal.category());
        }
        if (!setup.getCuisines().isEmpty()
                && setup.getCuisines().stream().noneMatch(cuisine -> cuisine.equalsIgnoreCase(meal.cuisine()))) {
            broken.add("does not cook " + meal.cuisine());
        }
        if (meal.diets().contains(DietTag.VEGAN) && !setup.getDiets().contains(DietTag.VEGAN)) {
            broken.add("cannot cook vegan");
        } else if (meal.diets().contains(DietTag.VEGETARIAN)
                && setup.getDiets().stream().noneMatch(diet -> diet == DietTag.VEGAN || diet == DietTag.VEGETARIAN)) {
            broken.add("cannot cook vegetarian");
        }
        if (setup.portionsOn(day) == 0) {
            broken.add("is closed on " + day);
        }
        return broken;
    }

    /** Empty when these portions still fit, in total and for every category (BR-17). */
    public Optional<String> lackOfRoom(Map<MealCategory, Integer> wanted) {
        int total = wanted.values().stream().mapToInt(Integer::intValue).sum();
        if (total > free()) {
            return Optional.of("has room for only " + Math.max(0, free()) + " more portions");
        }
        for (Map.Entry<MealCategory, Integer> part : wanted.entrySet()) {
            Optional<Integer> limit = setup.limitOf(part.getKey()).map(this::withoutBuffer);
            if (limit.isPresent() && used.getOrDefault(part.getKey(), 0) + part.getValue() > limit.get()) {
                return Optional.of("has no more room for " + part.getKey());
            }
        }
        return Optional.empty();
    }

    void take(MealCategory category, int portions) {
        used.merge(category, portions, Integer::sum);
    }

    private int withoutBuffer(int portions) {
        return portions * (100 - bufferPercent) / 100;
    }
}
