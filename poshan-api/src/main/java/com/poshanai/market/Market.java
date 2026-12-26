package com.poshanai.market;

import com.poshanai.platform.InvalidInputException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Currency;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * One country the service can sell in.
 *
 * @param code the two-letter country code, as it stands in the database
 * @param highestPriceCents the most a single meal or piece of work may cost there, against slips of the keyboard
 * @param open whether customers are served; partners and areas can be prepared before
 */
public record Market(
        String code,
        String name,
        Currency currency,
        ZoneId timeZone,
        Pattern postcodePattern,
        String postcodeExample,
        int highestPriceCents,
        boolean open) {

    public boolean hasPostcode(String postcode) {
        return postcodePattern.matcher(postcode).matches();
    }

    /** For example €8.90 or ₹180.00. */
    public String money(int cents) {
        String amount = "%d.%02d".formatted(Math.abs(cents) / 100, Math.abs(cents) % 100);
        return (cents < 0 ? "-" : "") + currency.getSymbol(Locale.ENGLISH) + amount;
    }

    public LocalDate today(Clock clock) {
        return LocalDate.ofInstant(clock.instant(), timeZone);
    }

    public void requirePrice(int cents) {
        if (cents > highestPriceCents) {
            throw new InvalidInputException("In " + name + " this can be at most " + money(highestPriceCents) + ".");
        }
    }
}
