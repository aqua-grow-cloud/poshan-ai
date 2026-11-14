package com.poshanai.catalogue.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** One ingredient of a recipe: how much, and whether that amount is an estimate of an informal measure. */
@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RecipeLine {

    @Column(name = "ingredient_id", nullable = false)
    private UUID ingredientId;

    @Column(name = "quantity_g", nullable = false)
    private BigDecimal quantityG;

    @Column(name = "quantity_estimated", nullable = false)
    private boolean quantityEstimated;

    private String note;

    public RecipeLine(UUID ingredientId, BigDecimal quantityG, boolean quantityEstimated, String note) {
        this.ingredientId = ingredientId;
        this.quantityG = quantityG;
        this.quantityEstimated = quantityEstimated;
        this.note = note;
    }

    public boolean sameAs(RecipeLine other) {
        return ingredientId.equals(other.ingredientId)
                && quantityG.compareTo(other.quantityG) == 0
                && quantityEstimated == other.quantityEstimated
                && Objects.equals(note, other.note);
    }
}
