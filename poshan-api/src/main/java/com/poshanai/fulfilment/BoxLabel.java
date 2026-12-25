package com.poshanai.fulfilment;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/** Everything that has to be printed on a box (BR-23). */
public record BoxLabel(
        String code,
        String firstName,
        String kitchen,
        String kitchenAddress,
        Set<String> handledInKitchen,
        LocalDate packedOn,
        LocalDate serviceDate,
        List<LabelMeal> meals) {}
