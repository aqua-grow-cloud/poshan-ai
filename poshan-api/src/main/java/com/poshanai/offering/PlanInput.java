package com.poshanai.offering;

import com.poshanai.catalogue.DietTag;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;

/** @param weeks how many different weeks the plan has; they take turns */
public record PlanInput(
        @NotBlank @Size(max = 150) String name,
        @NotNull @Size(max = 200) String goal,
        @NotNull @Size(max = 2000) String description,
        @Schema(nullable = true) DietTag diet,
        @Min(1) @Max(4) int weeks,
        @NotEmpty Set<MealCategory> categories,
        @NotNull @Size(max = 420) List<@Valid PlanSlotInput> slots) {}
