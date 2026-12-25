package com.poshanai.fulfilment;

import com.poshanai.catalogue.DietTag;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** @param bookedPortions accepted portions per production day from today on */
public record KitchenSetupView(
        UUID kitchenId,
        int dailyPortions,
        List<OpeningHours> hours,
        List<CategoryLimit> categories,
        Set<String> cuisines,
        Set<DietTag> diets,
        List<DayCapacity> days,
        Map<LocalDate, Integer> bookedPortions) {}
