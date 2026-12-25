package com.poshanai.fulfilment.internal;

import com.poshanai.catalogue.DietTag;
import com.poshanai.fulfilment.CategoryLimit;
import com.poshanai.fulfilment.DayCapacity;
import com.poshanai.fulfilment.KitchenSetupInput;
import com.poshanai.fulfilment.OpeningHours;
import com.poshanai.offering.MealCategory;
import com.poshanai.platform.AssignedIdEntity;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** What a kitchen can cook, how much and when. Has the same id as the kitchen. */
@Entity
@Table(schema = "fulfilment", name = "kitchen_setup")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class KitchenSetup extends AssignedIdEntity {

    @Column(name = "daily_portions", nullable = false)
    private int dailyPortions;

    @ElementCollection
    @CollectionTable(schema = "fulfilment", name = "kitchen_hours", joinColumns = @JoinColumn(name = "kitchen_id"))
    private Set<OpeningHours> hours = new HashSet<>();

    @ElementCollection
    @CollectionTable(schema = "fulfilment", name = "kitchen_category", joinColumns = @JoinColumn(name = "kitchen_id"))
    private Set<CategoryLimit> categories = new HashSet<>();

    @ElementCollection
    @CollectionTable(schema = "fulfilment", name = "kitchen_cuisine", joinColumns = @JoinColumn(name = "kitchen_id"))
    @Column(name = "cuisine", nullable = false)
    private Set<String> cuisines = new HashSet<>();

    @ElementCollection
    @CollectionTable(schema = "fulfilment", name = "kitchen_diet", joinColumns = @JoinColumn(name = "kitchen_id"))
    @Column(name = "diet", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<DietTag> diets = new HashSet<>();

    @ElementCollection
    @CollectionTable(schema = "fulfilment", name = "kitchen_day", joinColumns = @JoinColumn(name = "kitchen_id"))
    private Set<DayCapacity> days = new HashSet<>();

    @Version
    private Long version;

    public KitchenSetup(UUID kitchenId) {
        super(kitchenId);
    }

    public void write(KitchenSetupInput input) {
        this.dailyPortions = input.dailyPortions();
        replace(hours, input.hours());
        replace(categories, input.categories());
        replace(cuisines, input.cuisines().stream().map(String::strip).toList());
        replace(diets, input.diets());
        replace(days, input.days());
    }

    /** Portions on a production day, before the buffer; 0 when closed. */
    public int portionsOn(LocalDate day) {
        return days.stream()
                .filter(other -> other.day().equals(day))
                .findFirst()
                .map(DayCapacity::portions)
                .orElse(isOpenOn(day.getDayOfWeek()) ? dailyPortions : 0);
    }

    /** Empty when the category has no limit of its own; 0 when the kitchen does not cook it. */
    public Optional<Integer> limitOf(MealCategory category) {
        return categories.stream()
                .filter(limit -> limit.category() == category)
                .findFirst()
                .map(limit -> Optional.ofNullable(limit.maxPortions()))
                .orElse(Optional.of(0));
    }

    private boolean isOpenOn(DayOfWeek weekday) {
        return hours.stream().anyMatch(open -> open.weekday() == weekday);
    }

    private static <T> void replace(Set<T> current, Collection<T> wanted) {
        current.retainAll(wanted);
        current.addAll(wanted);
    }
}
