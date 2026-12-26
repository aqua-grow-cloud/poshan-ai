package com.poshanai.market;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZoneId;
import java.util.Currency;
import java.util.regex.Pattern;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MarketTest {

    @ParameterizedTest
    @CsvSource({"EUR,890,€8.90", "EUR,5,€0.05", "EUR,-50,-€0.50", "INR,18000,₹180.00"})
    void moneyIsWrittenInTheCurrencyOfTheMarket(String currency, int cents, String text) {
        Market market = new Market(
                "XX",
                "Test",
                Currency.getInstance(currency),
                ZoneId.of("UTC"),
                Pattern.compile("[0-9]+"),
                "1",
                1_000,
                true);
        assertThat(market.money(cents)).isEqualTo(text);
    }
}
