package com.poshanai.ordering;

import com.poshanai.offering.MealCategory;
import com.poshanai.servicearea.DeliveryWindow;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public record CheckoutRequest(
        @NotNull UUID planId,
        @NotEmpty Set<MealCategory> categories,
        @NotEmpty Set<DayOfWeek> days,
        @NotEmpty Set<DeliveryWindow> windows,
        @Min(1) @Max(10) int portions,
        @NotNull LocalDate startWeek,
        @NotNull @Size(max = 35) List<@Valid CellChoice> choices) {

    public Optional<CellChoice> choiceFor(DayOfWeek weekday, MealCategory category) {
        return choices.stream()
                .filter(choice -> choice.weekday() == weekday && choice.category() == category)
                .findFirst();
    }
}
