package com.poshanai.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** @param taxCents the tax contained in {@code grossCents} */
public record TaxPart(BigDecimal taxPercent, int grossCents, int taxCents) {

    /** Adds the lines up per tax rate and takes the tax out of each sum once, so rounding does not pile up. */
    public static List<TaxPart> of(Collection<MoneyLine> lines) {
        Map<BigDecimal, Integer> gross = new TreeMap<>();
        lines.forEach(line -> gross.merge(line.taxPercent(), line.amountCents(), Integer::sum));
        return gross.entrySet().stream()
                .map(entry -> new TaxPart(
                        entry.getKey(),
                        entry.getValue(),
                        BigDecimal.valueOf(entry.getValue())
                                .multiply(entry.getKey())
                                .divide(entry.getKey().add(BigDecimal.valueOf(100)), 0, RoundingMode.HALF_UP)
                                .intValue()))
                .toList();
    }
}
