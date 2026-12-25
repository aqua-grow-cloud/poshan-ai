package com.poshanai.fulfilment;

import com.poshanai.catalogue.Allergen;
import com.poshanai.offering.MealCategory;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * One meal to cook.
 *
 * @param payCents per portion; for a proposal the pay that is agreed today
 * @param changeNote what changed after it was accepted, until somebody confirms it
 * @param temperatureProblem why the last measurement does not allow packing
 */
public record KitchenBatchView(
        UUID id,
        String name,
        MealCategory category,
        LocalDate serviceDate,
        LocalDate productionDate,
        Instant readyBy,
        int portions,
        BatchStatus status,
        @Schema(nullable = true) Instant respondBy,
        @Schema(nullable = true) Integer payCents,
        boolean held,
        @Schema(nullable = true) String changeNote,
        Set<Allergen> allergens,
        int portionG,
        String packaging,
        List<String> steps,
        @Schema(nullable = true) BigDecimal minCoreCelsius,
        @Schema(nullable = true) BigDecimal maxStorageCelsius,
        List<NeedView> needs,
        List<LotView> lots,
        @Schema(nullable = true) BigDecimal coreCelsius,
        @Schema(nullable = true) BigDecimal chilledCelsius,
        @Schema(nullable = true) String temperatureProblem) {}
