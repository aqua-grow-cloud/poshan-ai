package com.poshanai.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.poshanai.platform.InvalidInputException;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Currency;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MarketTest {

    private static final PostalAddress FLAT =
            new PostalAddress("Road 12, Banjara Hills", "Flat 4B, Lotus Residency", "500034", "Hyderabad", "Telangana");

    private final Market german = market("EUR", AddressForm.STREET_AND_NUMBER);
    private final Market indian = market("INR", AddressForm.BUILDING_AND_STREET);

    @ParameterizedTest
    @CsvSource({"EUR,890,€8.90", "EUR,5,€0.05", "EUR,-50,-€0.50", "INR,18000,₹180.00"})
    void moneyIsWrittenInTheCurrencyOfTheMarket(String currency, int cents, String text) {
        assertThat(market(currency, AddressForm.STREET_AND_NUMBER).money(cents)).isEqualTo(text);
    }

    @Test
    void anAddressIsWrittenAsItIsUsualThere() {
        assertThat(german.lines(new PostalAddress("Herdweg", "12", "70173", "Stuttgart", null)))
                .containsExactly("Herdweg 12", "70173 Stuttgart");
        assertThat(indian.lines(FLAT))
                .containsExactly("Flat 4B, Lotus Residency", "Road 12, Banjara Hills", "Hyderabad, Telangana 500034");
    }

    @Test
    void aPostcodeMayBeTypedWithSpaces() {
        assertThat(indian.postcode(" 500 034 ")).isEqualTo("500034");
        assertThatThrownBy(() -> indian.postcode("70173")).hasMessage("A PIN code in India looks like 500001.");
        assertThatThrownBy(() -> indian.postcode("050001")).isInstanceOf(InvalidInputException.class);
    }

    @Test
    void aRegionIsAskedForOnlyWhereThereAreSome() {
        assertThat(indian.check(FLAT)).isEqualTo(FLAT);
        assertThatThrownBy(() -> indian.check(new PostalAddress("Road 12", "4B", "500034", "Hyderabad", "Bavaria")))
                .isInstanceOf(InvalidInputException.class);
        assertThatThrownBy(() -> indian.check(new PostalAddress("Road 12", "4B", "500034", "Hyderabad", null)))
                .isInstanceOf(InvalidInputException.class);
        assertThat(german.check(new PostalAddress(" Herdweg ", "12", "70173", "Stuttgart", "")))
                .isEqualTo(new PostalAddress("Herdweg", "12", "70173", "Stuttgart", null));
        assertThatThrownBy(() -> german.check(new PostalAddress("Herdweg", "12", "70173", "Stuttgart", "Telangana")))
                .isInstanceOf(InvalidInputException.class);
    }

    private static Market market(String currency, AddressForm form) {
        boolean india = form == AddressForm.BUILDING_AND_STREET;
        return new Market(
                india ? "IN" : "DE",
                india ? "India" : "Germany",
                Currency.getInstance(currency),
                ZoneId.of("UTC"),
                india ? "PIN code" : "postcode",
                Pattern.compile(india ? "[1-9][0-9]{5}" : "[0-9]{5}"),
                india ? "500001" : "70173",
                india ? List.of("Goa", "Telangana") : List.of(),
                form,
                india ? BankAccountForm.ACCOUNT_AND_IFSC : BankAccountForm.IBAN,
                1_000,
                Duration.ZERO,
                null,
                india,
                !india,
                Map.of("MILK", "Milk"),
                true);
    }
}
