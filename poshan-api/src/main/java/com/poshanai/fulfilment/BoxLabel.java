package com.poshanai.fulfilment;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Everything that has to be printed on a box (BR-23).
 *
 * @param kitchenLicence null where the country asks for none
 */
public record BoxLabel(
        String code,
        String firstName,
        String kitchen,
        String kitchenAddress,
        @Schema(nullable = true) String kitchenLicence,
        Set<String> handledInKitchen,
        LocalDate packedOn,
        LocalDate serviceDate,
        List<LabelMeal> meals) {}
