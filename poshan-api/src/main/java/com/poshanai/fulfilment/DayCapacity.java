package com.poshanai.fulfilment;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** Another number of portions for one production day; 0 means closed. */
@Embeddable
public record DayCapacity(
        @NotNull @Column(nullable = false) LocalDate day,
        @Min(0) @Max(100_000) @Column(nullable = false) int portions) {}
