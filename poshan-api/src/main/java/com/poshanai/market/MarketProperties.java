package com.poshanai.market;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Month;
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

    record Place(@NotBlank String name, @NotBlank String code, List<@NotBlank String> taxShares) {

        Region toRegion() {
            return new Region(name, code, taxShares);
        }
    }

    record Number(@NotBlank String name, @NotNull java.util.regex.Pattern pattern, String looks) {

        NumberRule toRule() {
            return new NumberRule(name, pattern.pattern(), looks);
        }
    }

    /** The versions of the legal texts, each a file under {@code resources/legal}. */
    record Texts(
            @NotBlank String customerTerms,
            @NotBlank String partnerTerms,
            @NotBlank String privacy) {}

    record SalesTax(
            @NotBlank String name,
            @NotEmpty List<@NotNull @DecimalMin("0") BigDecimal> rates,
            @NotEmpty List<@NotBlank String> shares,
            List<@NotBlank String> sharesElsewhere,
            String serviceCode,
            String invoiceNote,
            @NotNull Month yearStart) {

        Tax toTax() {
            return new Tax(
                    name,
                    rates,
                    shares,
                    sharesElsewhere == null ? List.of() : sharesElsewhere,
                    serviceCode,
                    invoiceNote,
                    yearStart);
        }
    }

    record Profile(
            @NotBlank String name,
            @NotNull Currency currency,
            @NotNull ZoneId timeZone,
            @NotBlank String postcodeName,
            @NotNull java.util.regex.Pattern postcodePattern,
            @NotBlank String postcodeExample,
            List<@NotNull @Valid Place> regions,
            @NotNull AddressForm addressForm,
            @NotNull BankAccountForm bankAccount,
            @Positive int highestPriceCents,
            @NotNull Duration paymentNotice,
            @Valid Licence foodLicence,
            @NotNull Boolean vegetarianMark,
            @NotNull Boolean eggsVegetarian,
            @NotEmpty Map<@NotBlank String, @NotBlank String> allergens,
            @NotNull @Valid SalesTax tax,
            @NotBlank String seller,
            String sellerTaxNumber,
            @NotNull @Valid Number partnerTaxNumber,
            @Valid Number partnerSalesTaxNumber,
            @NotNull @Valid Texts legal,
            @NotBlank String companyDetails,
            @NotBlank String customerCare,
            @NotBlank String complaintsContact,
            boolean open) {

        Legal toLegal() {
            return new Legal(
                    legal.customerTerms(),
                    legal.partnerTerms(),
                    legal.privacy(),
                    companyDetails,
                    customerCare,
                    complaintsContact);
        }

        List<Region> toRegions() {
            return regions == null
                    ? List.of()
                    : regions.stream().map(Place::toRegion).toList();
        }

        private boolean hasSellerTaxNumber() {
            return sellerTaxNumber != null && !sellerTaxNumber.isBlank();
        }

        String sellerOnInvoices() {
            return hasSellerTaxNumber() ? seller + ", " + partnerSalesTaxNumber.name() + " " + sellerTaxNumber : seller;
        }

        /** The state our own tax number is from; null without a number or where there are no states. */
        Region sellerRegion() {
            return hasSellerTaxNumber()
                    ? toRegions().stream()
                            .filter(region -> sellerTaxNumber.startsWith(region.code()))
                            .findFirst()
                            .orElse(null)
                    : null;
        }

        @AssertTrue(message = "needs our own tax number to look like the partners' and to be from a state on the list")
        boolean isSellerTaxNumberValid() {
            return !hasSellerTaxNumber()
                    || partnerSalesTaxNumber != null
                            && partnerSalesTaxNumber.pattern() != null
                            && partnerSalesTaxNumber
                                    .pattern()
                                    .matcher(sellerTaxNumber)
                                    .matches()
                            && (toRegions().isEmpty() || sellerRegion() != null);
        }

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
