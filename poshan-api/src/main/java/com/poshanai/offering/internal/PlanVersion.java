package com.poshanai.offering.internal;

import com.poshanai.catalogue.DietTag;
import com.poshanai.offering.MealCategory;
import com.poshanai.offering.PlanInput;
import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(schema = "offering", name = "plan_version")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PlanVersion extends AssignedIdEntity {

    @Column(name = "plan_id", nullable = false, updatable = false)
    private UUID planId;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(name = "version_no", nullable = false, updatable = false)
    private int versionNo;

    @Embedded
    private ReviewState review;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String goal;

    @Column(nullable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    private DietTag diet;

    @Column(nullable = false)
    private int weeks;

    /** The Monday of the first service week this version is used for; set when it is published. */
    @Column(name = "first_week")
    private LocalDate firstWeek;

    @ElementCollection
    @CollectionTable(
            schema = "offering",
            name = "plan_version_category",
            joinColumns = @JoinColumn(name = "plan_version_id"))
    @Column(name = "category", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<MealCategory> categories = new HashSet<>();

    @ElementCollection
    @CollectionTable(schema = "offering", name = "plan_slot", joinColumns = @JoinColumn(name = "plan_version_id"))
    private Set<PlanSlot> slots = new HashSet<>();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    public PlanVersion(UUID planId, UUID organisationId, int versionNo, PlanInput input, Instant now) {
        super(Ids.newId());
        this.planId = planId;
        this.organisationId = organisationId;
        this.versionNo = versionNo;
        this.review = ReviewState.draft();
        write(input, now);
    }

    public void edit(PlanInput input, Instant now) {
        review.requireEditable();
        write(input, now);
    }

    public void publishFrom(LocalDate firstWeek, Instant now) {
        review.publish(now);
        this.firstWeek = firstWeek;
    }

    /** Which of the plan's weeks is served in this service week. */
    public int weekFor(LocalDate serviceWeek) {
        return (int) (ChronoUnit.WEEKS.between(firstWeek, serviceWeek) % weeks) + 1;
    }

    /** The places without a meal, for example {@code 1/MONDAY/LUNCH}. */
    public List<String> emptyCells() {
        Set<String> filled = slots.stream()
                .filter(slot -> slot.getOption() == 0)
                .map(PlanSlot::place)
                .collect(Collectors.toSet());
        List<String> empty = new ArrayList<>();
        for (int week = 1; week <= weeks; week++) {
            for (DayOfWeek day : DayOfWeek.values()) {
                for (MealCategory category : new TreeSet<>(categories)) {
                    String place = week + "/" + day + "/" + category;
                    if (!filled.contains(place + "/0")) {
                        empty.add(place);
                    }
                }
            }
        }
        return empty;
    }

    public String allText() {
        return String.join("\n", name, goal, description);
    }

    private void write(PlanInput input, Instant now) {
        Set<PlanSlot> wanted = input.slots().stream().map(PlanSlot::new).collect(Collectors.toSet());
        if (wanted.stream().map(PlanSlot::place).distinct().count()
                != input.slots().size()) {
            throw new InvalidInputException("Two meals are in the same place.");
        }
        if (wanted.stream()
                .anyMatch(slot ->
                        slot.getWeek() > input.weeks() || !input.categories().contains(slot.getCategory()))) {
            throw new InvalidInputException("A meal is in a week or category that this plan does not have.");
        }
        this.name = input.name().strip();
        this.goal = input.goal().strip();
        this.description = input.description().strip();
        this.diet = input.diet();
        this.weeks = input.weeks();
        this.categories.retainAll(input.categories());
        this.categories.addAll(input.categories());
        this.slots.clear();
        this.slots.addAll(wanted);
        this.updatedAt = now;
    }
}
