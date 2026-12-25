package com.poshanai.fulfilment;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.validation.constraints.NotNull;
import java.time.DayOfWeek;
import java.time.LocalTime;

@Embeddable
public record OpeningHours(
        @NotNull @Enumerated(EnumType.STRING) @Column(nullable = false)
        DayOfWeek weekday,

        @NotNull @Column(nullable = false) LocalTime opens,
        @NotNull @Column(nullable = false) LocalTime closes) {}
