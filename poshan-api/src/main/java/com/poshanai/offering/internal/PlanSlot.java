package com.poshanai.offering.internal;

import com.poshanai.offering.MealCategory;
import com.poshanai.offering.PlanSlotInput;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.DayOfWeek;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlanSlot {

    @Column(name = "week_no", nullable = false)
    private int week;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DayOfWeek weekday;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MealCategory category;

    @Column(name = "option_no", nullable = false)
    private int option;

    @Column(name = "meal_id", nullable = false)
    private UUID mealId;

    PlanSlot(PlanSlotInput input) {
        this.week = input.week();
        this.weekday = input.weekday();
        this.category = input.category();
        this.option = input.option();
        this.mealId = input.mealId();
    }

    /** Everything but the meal: two slots at the same place would compete. */
    public String place() {
        return week + "/" + weekday + "/" + category + "/" + option;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof PlanSlot slot && place().equals(slot.place()) && mealId.equals(slot.mealId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(place(), mealId);
    }
}
