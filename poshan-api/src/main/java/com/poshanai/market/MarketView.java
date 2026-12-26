package com.poshanai.market;

public record MarketView(
        String code, String name, String currency, String timeZone, String postcodeExample, boolean open) {}
