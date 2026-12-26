package com.poshanai.market;

import com.poshanai.platform.InvalidInputException;
import java.math.BigDecimal;
import java.time.Month;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The tax on sales in a market, and what an invoice there has to say about it.
 *
 * @param name what people there call it
 * @param rates the rates a meal can have, the usual one first
 * @param shares the taxes that each get an equal part of it
 * @param sharesElsewhere the same for a delivery to another state than the seller's; empty where that changes nothing
 * @param serviceCode the official code of what we sell; null where none is asked for
 * @param invoiceNote a sentence every invoice has to carry; null for none
 * @param yearStart the month in which invoice numbers start again
 */
public record Tax(
        String name,
        List<BigDecimal> rates,
        List<String> shares,
        List<String> sharesElsewhere,
        String serviceCode,
        String invoiceNote,
        Month yearStart) {

    public void requireRate(BigDecimal percent) {
        if (rates.stream().noneMatch(rate -> rate.compareTo(percent) == 0)) {
            throw new InvalidInputException(name + " can be "
                    + rates.stream().map(rate -> rate.toPlainString() + " %").collect(Collectors.joining(" or "))
                    + ".");
        }
    }
}
