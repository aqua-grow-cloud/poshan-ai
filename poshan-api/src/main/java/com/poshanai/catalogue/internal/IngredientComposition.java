package com.poshanai.catalogue.internal;

import com.poshanai.platform.AssignedIdEntity;
import com.poshanai.platform.Ids;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Composition per 100 g of one ingredient. A null value means the data is missing, never zero. */
@Entity
@Table(schema = "catalogue", name = "ingredient_composition")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IngredientComposition extends AssignedIdEntity {

    @Column(name = "ingredient_id", nullable = false, updatable = false)
    private UUID ingredientId;

    @Column(name = "source_id", nullable = false)
    private UUID sourceId;

    @Column(name = "source_record_ref", nullable = false)
    private String sourceRecordRef;

    private BigDecimal kcal;

    @Column(name = "protein_g")
    private BigDecimal proteinG;

    @Column(name = "carbs_g")
    private BigDecimal carbsG;

    @Column(name = "fat_g")
    private BigDecimal fatG;

    @Column(name = "fibre_g")
    private BigDecimal fibreG;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    private IngredientComposition(UUID ingredientId, CompositionValues values, Instant now) {
        super(Ids.newId());
        this.ingredientId = ingredientId;
        replaceWith(values, now);
    }

    public static IngredientComposition of(UUID ingredientId, CompositionValues values, Instant now) {
        return new IngredientComposition(ingredientId, values, now);
    }

    public void replaceWith(CompositionValues values, Instant now) {
        this.sourceId = values.sourceId();
        this.sourceRecordRef = values.sourceRecordRef();
        this.kcal = values.kcal();
        this.proteinG = values.proteinG();
        this.carbsG = values.carbsG();
        this.fatG = values.fatG();
        this.fibreG = values.fibreG();
        this.updatedAt = now;
    }

    /** True when an import would not change anything. Amounts are compared by value, not by decimal places. */
    public boolean matches(CompositionValues values) {
        return sourceId.equals(values.sourceId())
                && sourceRecordRef.equals(values.sourceRecordRef())
                && sameAmount(kcal, values.kcal())
                && sameAmount(proteinG, values.proteinG())
                && sameAmount(carbsG, values.carbsG())
                && sameAmount(fatG, values.fatG())
                && sameAmount(fibreG, values.fibreG());
    }

    private static boolean sameAmount(BigDecimal stored, BigDecimal imported) {
        return stored == null ? imported == null : imported != null && stored.compareTo(imported) == 0;
    }

    public boolean isMissingAnyValue() {
        // The sourced kcal value is stored but never used: calories are calculated from the macros.
        return proteinG == null || carbsG == null || fatG == null || fibreG == null;
    }
}
