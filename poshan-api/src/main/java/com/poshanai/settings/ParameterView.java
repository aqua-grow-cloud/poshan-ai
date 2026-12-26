package com.poshanai.settings;

import java.util.List;

/**
 * @param amount whether the value is money, in hundredths of the market's currency
 * @param values one for each market
 */
public record ParameterView(BusinessParameter parameter, boolean amount, List<MarketValue> values) {

    public record MarketValue(String market, String defaultValue, String currentValue) {}
}
