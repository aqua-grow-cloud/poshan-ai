package com.poshanai.market;

import java.util.List;

/**
 * What the web app needs to know about a country.
 *
 * @param postcodePattern a regular expression for the whole postcode, simple enough for every language
 * @param paymentNoticeHours how long before an automatic payment a customer is told; 0 where no notice is due
 */
public record MarketView(
        String code,
        String name,
        String currency,
        String timeZone,
        String postcodeName,
        String postcodePattern,
        String postcodeExample,
        List<String> regions,
        AddressForm addressForm,
        BankAccountForm bankAccount,
        long paymentNoticeHours,
        boolean open) {}
