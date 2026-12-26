package com.poshanai.settings;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.context.properties.bind.Name;
import org.springframework.validation.annotation.Validated;

/**
 * Where a market starts from other values than the rest: {@code poshan.commercial.markets.<code>.parameters}. A value
 * that its parameter would refuse stops the start.
 */
@Validated
@ConfigurationProperties(prefix = "poshan.commercial")
record MarketParameters(@NotNull Map<String, @Valid Profile> markets) {

    record Profile(@DefaultValue Map<BusinessParameter, @Valid Start> parameters) {}

    /** @param max the highest value allowed there; null for the usual one */
    record Start(@Name("default") @NotNull String value, Integer max) {}

    MarketParameters {
        markets.values()
                .forEach(profile -> profile.parameters()
                        .forEach((parameter, start) -> parameter.check(start.value(), start.max())));
    }

    /** @param market null for the value that counts where a market has none of its own */
    String startOf(BusinessParameter parameter, String market) {
        Start own = own(parameter, market);
        return own == null ? parameter.defaultValue() : own.value();
    }

    void check(BusinessParameter parameter, String market, String value) {
        Start own = own(parameter, market);
        parameter.check(value, own == null ? null : own.max());
    }

    private Start own(BusinessParameter parameter, String market) {
        Profile profile = market == null ? null : markets.get(market);
        return profile == null ? null : profile.parameters().get(parameter);
    }
}
