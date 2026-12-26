package com.poshanai.market;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.poshanai.platform.InvalidInputException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.Month;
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

    private static final Region TELANGANA = new Region("Telangana", "36", null);
    private static final Region LADAKH = new Region("Ladakh", "38", List.of("CGST", "UTGST"));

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

    @Test
    void invoiceNumbersStartAgainWithTheTaxYear() {
        assertThat(german.invoiceSeries(LocalDate.of(2026, 12, 31))).isEqualTo("DE-2026");
        assertThat(german.invoiceSeries(LocalDate.of(2027, 1, 1))).isEqualTo("DE-2027");
        assertThat(indian.invoiceSeries(LocalDate.of(2027, 3, 31))).isEqualTo("IN-26-27");
        assertThat(indian.invoiceSeries(LocalDate.of(2027, 4, 1))).isEqualTo("IN-27-28");
        assertThat(indian.invoiceSeries(LocalDate.of(2099, 4, 1))).isEqualTo("IN-99-00");
    }

    @Test
    void theTaxesDependOnTheStateOfTheSellerAndTheCustomer() {
        Market fromTelangana = market("INR", AddressForm.BUILDING_AND_STREET, TELANGANA);
        assertThat(fromTelangana.taxShares("Telangana")).containsExactly("CGST", "SGST");
        assertThat(fromTelangana.taxShares("Goa")).containsExactly("IGST");
        assertThat(market("INR", AddressForm.BUILDING_AND_STREET, LADAKH).taxShares("Ladakh"))
                .containsExactly("CGST", "UTGST");
        assertThat(indian.taxShares("Goa")).as("our own state is not known yet").containsExactly("CGST", "SGST");
        assertThat(german.taxShares(null)).containsExactly("VAT");
    }

    private static Market market(String currency, AddressForm form) {
        return market(currency, form, null);
    }

    private static Market market(String currency, AddressForm form, Region sellerRegion) {
        boolean india = form == AddressForm.BUILDING_AND_STREET;
        return new Market(
                india ? "IN" : "DE",
                india ? "India" : "Germany",
                Currency.getInstance(currency),
                ZoneId.of("UTC"),
                india ? "PIN code" : "postcode",
                Pattern.compile(india ? "[1-9][0-9]{5}" : "[0-9]{5}"),
                india ? "500001" : "70173",
                india ? List.of(new Region("Goa", "30", null), TELANGANA, LADAKH) : List.of(),
                form,
                india ? BankAccountForm.ACCOUNT_AND_IFSC : BankAccountForm.IBAN,
                1_000,
                Duration.ZERO,
                null,
                india,
                !india,
                Map.of("MILK", "Milk"),
                india
                        ? new Tax(
                                "GST",
                                List.of(BigDecimal.valueOf(5)),
                                List.of("CGST", "SGST"),
                                List.of("IGST"),
                                "SAC 1",
                                null,
                                Month.APRIL)
                        : new Tax(
                                "VAT",
                                List.of(BigDecimal.valueOf(7)),
                                List.of("VAT"),
                                List.of(),
                                null,
                                null,
                                Month.JANUARY),
                "Seller",
                sellerRegion,
                new NumberRule("tax number", ".+", null),
                null,
                new Legal("1", "1", "1", "Company", "Care", "Complaints"),
                true);
    }
}
