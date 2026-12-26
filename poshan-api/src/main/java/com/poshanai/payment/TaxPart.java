package com.poshanai.payment;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * @param taxCents the tax contained in {@code grossCents}: the sum of its shares
 * @param shares the taxes it consists of, all equally high
 */
public record TaxPart(BigDecimal taxPercent, int grossCents, int taxCents, List<TaxShare> shares) {

    /** Adds the lines up per tax rate and takes the tax out of each sum once, so rounding does not pile up. */
    public static List<TaxPart> of(Collection<MoneyLine> lines, List<String> shares) {
        Map<BigDecimal, Integer> gross = new TreeMap<>();
        lines.forEach(line -> gross.merge(line.taxPercent(), line.amountCents(), Integer::sum));
        return gross.entrySet().stream()
                .map(entry -> of(entry.getKey(), entry.getValue(), shares))
                .toList();
    }

    private static TaxPart of(BigDecimal taxPercent, int grossCents, List<String> names) {
        BigDecimal percent = taxPercent.divide(BigDecimal.valueOf(names.size()), MathContext.DECIMAL32);
        int cents = BigDecimal.valueOf(grossCents)
                .multiply(percent)
                .divide(taxPercent.add(BigDecimal.valueOf(100)), 0, RoundingMode.HALF_UP)
                .intValue();
        return new TaxPart(
                taxPercent,
                grossCents,
                cents * names.size(),
                names.stream().map(name -> new TaxShare(name, percent, cents)).toList());
    }
}
