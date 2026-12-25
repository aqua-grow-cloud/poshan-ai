package com.poshanai.offering.internal;

import com.poshanai.offering.QuantityUnit;
import com.poshanai.offering.RecipeLineInput;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.math.BigDecimal;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VersionLine {

    @Column(name = "ingredient_id", nullable = false)
    private UUID ingredientId;

    @Column(nullable = false)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private QuantityUnit unit;

    @Column(name = "loss_percent", nullable = false)
    private int lossPercent;

    private String note;

    VersionLine(RecipeLineInput input) {
        this.ingredientId = input.ingredientId();
        this.quantity = input.quantity();
        this.unit = input.unit();
        this.lossPercent = input.lossPercent();
        this.note = input.note();
    }
}
