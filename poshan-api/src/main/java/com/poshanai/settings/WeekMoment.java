package com.poshanai.settings;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** A day and time that comes back every week. */
public record WeekMoment(DayOfWeek day, LocalTime time) implements Comparable<WeekMoment> {

    static WeekMoment parse(String value) {
        String[] parts = value.split(" ");
        if (parts.length != 2) {
            throw new IllegalArgumentException("day and time expected");
        }
        return new WeekMoment(DayOfWeek.valueOf(parts[0]), LocalTime.parse(parts[1]));
    }

    /** This moment in the week that starts on the given Monday. */
    public LocalDateTime inWeekOf(LocalDate monday) {
        return monday.plusDays(day.getValue() - 1L).atTime(time);
    }

    @Override
    public int compareTo(WeekMoment other) {
        int byDay = day.compareTo(other.day);
        return byDay != 0 ? byDay : time.compareTo(other.time);
    }
}
