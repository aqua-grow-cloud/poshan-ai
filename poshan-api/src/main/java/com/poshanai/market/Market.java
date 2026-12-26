package com.poshanai.market;

import com.poshanai.platform.InvalidInputException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Currency;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * One country the service can sell in.
 *
 * @param code the two-letter country code, as it stands in the database
 * @param postcodeName what people there call a postcode, as it stands inside a sentence
 * @param regions the states an address names, or none
 * @param highestPriceCents the most a single meal or piece of work may cost there, against slips of the keyboard
 * @param paymentNotice how long before an automatic payment a customer has to be told; zero where no notice is due
 * @param foodLicence the licence number of a kitchen that food has to carry; null where none is asked for
 * @param vegetarianMark whether every meal has to be marked as vegetarian or not
 * @param eggsVegetarian whether food with egg counts as vegetarian
 * @param allergens the allergens that have to be named, with their names there; others are shown all the same
 * @param open whether customers are served; partners and areas can be prepared before
 */
public record Market(
        String code,
        String name,
        Currency currency,
        ZoneId timeZone,
        String postcodeName,
        Pattern postcodePattern,
        String postcodeExample,
        List<String> regions,
        AddressForm addressForm,
        BankAccountForm bankAccount,
        int highestPriceCents,
        Duration paymentNotice,
        FoodLicence foodLicence,
        boolean vegetarianMark,
        boolean eggsVegetarian,
        Map<String, String> allergens,
        boolean open) {

    /** The postcode as we keep it. Spaces are forgiven: many people write 500 001. */
    public String postcode(String input) {
        return Stream.of(input.strip(), input.replaceAll("\\s", ""))
                .filter(postcode -> postcodePattern.matcher(postcode).matches())
                .findFirst()
                .orElseThrow(() -> new InvalidInputException(
                        "A " + postcodeName + " in " + name + " looks like " + postcodeExample + "."));
    }

    /** The address as we keep it, if it has everything an address needs there. */
    public PostalAddress check(PostalAddress address) {
        String region = address.region() == null || address.region().isBlank()
                ? null
                : address.region().strip();
        if (regions.isEmpty() ? region != null : region == null || !regions.contains(region)) {
            throw new InvalidInputException(
                    regions.isEmpty()
                            ? "Addresses in " + name + " have no state."
                            : "Choose a state of " + name + " for this address.");
        }
        return new PostalAddress(
                address.street().strip(),
                address.houseNumber().strip(),
                postcode(address.postcode()),
                address.city().strip(),
                region);
    }

    /** The address as it is written there, line by line and without a name. */
    public List<String> lines(PostalAddress address) {
        return switch (addressForm) {
            case STREET_AND_NUMBER ->
                List.of(address.street() + " " + address.houseNumber(), address.postcode() + " " + address.city());
            case BUILDING_AND_STREET ->
                List.of(
                        address.houseNumber(),
                        address.street(),
                        address.city() + (address.region() == null ? "" : ", " + address.region()) + " "
                                + address.postcode());
        };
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
