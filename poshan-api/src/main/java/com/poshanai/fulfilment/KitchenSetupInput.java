package com.poshanai.fulfilment;

import com.poshanai.catalogue.DietTag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;

/** @param cuisines empty when the kitchen cooks any */
public record KitchenSetupInput(
        @Min(0) @Max(100_000) int dailyPortions,
        @NotNull @Size(max = 7) List<@Valid OpeningHours> hours,
        @NotNull @Size(max = 5) List<@Valid CategoryLimit> categories,
        @NotNull @Size(max = 50) Set<@NotBlank @Size(max = 60) String> cuisines,
        @NotNull Set<DietTag> diets,
        @NotNull @Size(max = 400) List<@Valid DayCapacity> days) {}
