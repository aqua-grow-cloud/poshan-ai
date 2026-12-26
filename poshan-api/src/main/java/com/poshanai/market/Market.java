package com.poshanai.market;

import java.time.ZoneId;
import java.util.Currency;
import java.util.regex.Pattern;

/**
 * One country the service can sell in.
 *
 * @param code the two-letter country code, as it stands in the database
 * @param open whether customers are served; partners and areas can be prepared before
 */
public record Market(
        String code,
        String name,
        Currency currency,
        ZoneId timeZone,
        Pattern postcodePattern,
        String postcodeExample,
        boolean open) {

    public boolean hasPostcode(String postcode) {
        return postcodePattern.matcher(postcode).matches();
    }
}
