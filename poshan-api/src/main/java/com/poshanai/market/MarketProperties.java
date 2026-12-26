package com.poshanai.market;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** The markets under {@code poshan.commercial.markets}, by country code. A mistake here stops the start. */
@Validated
@ConfigurationProperties(prefix = "poshan.commercial")
record MarketProperties(@NotEmpty Map<@Pattern(regexp = "[A-Z]{2}") String, @NotNull @Valid Profile> markets) {

    record Licence(
            @NotBlank String name,
            @NotBlank String label,
            @NotNull java.util.regex.Pattern pattern,
            @NotBlank String looks,
            String own) {

        @AssertTrue(message = "needs our own licence number to look like the others")
        boolean isOwnValid() {
            return own == null
                    || own.isBlank()
                    || pattern == null
                    || pattern.matcher(own).matches();
        }

        FoodLicence toFoodLicence() {
            return new FoodLicence(name, label, pattern.pattern(), looks, own == null || own.isBlank() ? null : own);
        }
    }

    record Profile(
            @NotBlank String name,
            @NotNull Currency currency,
            @NotNull ZoneId timeZone,
            @NotBlank String postcodeName,
            @NotNull java.util.regex.Pattern postcodePattern,
            @NotBlank String postcodeExample,
            List<@NotBlank String> regions,
            @NotNull AddressForm addressForm,
            @NotNull BankAccountForm bankAccount,
            @Positive int highestPriceCents,
            @NotNull Duration paymentNotice,
            @Valid Licence foodLicence,
            @NotNull Boolean vegetarianMark,
            @NotNull Boolean eggsVegetarian,
            @NotEmpty Map<@NotBlank String, @NotBlank String> allergens,
            boolean open) {

        @AssertTrue(message = "needs a payment notice in whole hours")
        boolean isPaymentNoticeInHours() {
            return paymentNotice == null
                    || !paymentNotice.isNegative() && paymentNotice.equals(Duration.ofHours(paymentNotice.toHours()));
        }

        /** Everything stores and shows money in hundredths. */
        @AssertTrue(message = "needs a currency with two decimal places")
        boolean isCurrencyInHundredths() {
            return currency == null || currency.getDefaultFractionDigits() == 2;
        }
    }
}
