package com.poshanai.settings;

import com.poshanai.settings.internal.ParameterChange;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Where a value counts: in one area, in one market, or everywhere.
 *
 * @param market null for everywhere; always set together with an area
 */
record ParameterScope(String market, UUID areaId) {

    static ParameterScope of(ParameterChange change) {
        return new ParameterScope(change.getMarket(), change.getAreaId());
    }

    /**
     * The value in force here on a day. An area's own value wins over its market's, and that over the general one,
     * whichever was approved later.
     *
     * @param changes approved changes of one parameter, the newest first
     */
    Optional<String> valueFrom(List<ParameterChange> changes, LocalDate on) {
        List<ParameterChange> started = changes.stream()
                .filter(change -> !change.getEffectiveFrom().isAfter(on))
                .toList();
        return first(started, change -> areaId != null && areaId.equals(change.getAreaId()))
                .or(() -> first(
                        started,
                        change -> change.getAreaId() == null && market != null && market.equals(change.getMarket())))
                .or(() -> first(started, change -> change.getAreaId() == null && change.getMarket() == null));
    }

    private static Optional<String> first(List<ParameterChange> changes, Predicate<ParameterChange> which) {
        return changes.stream().filter(which).findFirst().map(ParameterChange::getValue);
    }
}
