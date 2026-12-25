package com.poshanai.settings;

import java.time.LocalTime;

public record TimeRange(LocalTime from, LocalTime to) {

    static TimeRange parse(String value) {
        String[] parts = value.split("-");
        if (parts.length != 2) {
            throw new IllegalArgumentException("two times expected");
        }
        TimeRange range = new TimeRange(LocalTime.parse(parts[0]), LocalTime.parse(parts[1]));
        if (!range.from.isBefore(range.to)) {
            throw new IllegalArgumentException("the end is not after the start");
        }
        return range;
    }
}
