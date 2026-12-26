package com.poshanai.market;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * What the web app needs to know about a country.
 *
 * @param postcodePattern a regular expression for the whole postcode, simple enough for every language
 * @param paymentNoticeHours how long before an automatic payment a customer is told; 0 where no notice is due
 * @param foodLicence the licence number food has to carry; null where none is asked for
 * @param vegetarianMark whether every meal is marked as vegetarian or not
 * @param allergens the allergens that have to be named, with their names there; others are shown all the same
 * @param taxRates the rates a meal can have, the usual one first
 * @param partnerTaxNumber the tax number every partner states
 * @param partnerSalesTaxNumber the number of partners who are registered for the tax on sales; null where none is known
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
        @Schema(nullable = true) FoodLicence foodLicence,
        boolean vegetarianMark,
        Map<String, String> allergens,
        String taxName,
        List<BigDecimal> taxRates,
        NumberRule partnerTaxNumber,
        @Schema(nullable = true) NumberRule partnerSalesTaxNumber,
        boolean open) {}
