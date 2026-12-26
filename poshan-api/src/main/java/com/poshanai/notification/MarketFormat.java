package com.poshanai.notification;

import com.poshanai.market.Market;
import com.poshanai.market.MarketService;
import com.poshanai.partner.OrganisationMarketService;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Amounts and times in a mail, as they are written where the meals are cooked and delivered. */
@Component
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class MarketFormat {

    private static final DateTimeFormatter MOMENT =
            DateTimeFormatter.ofPattern("EEEE d MMMM yyyy, HH:mm", Locale.ENGLISH);

    private final MarketService marketService;
    private final OrganisationMarketService organisationMarketService;

    String money(String market, int cents) {
        return marketService.require(market).money(cents);
    }

    String moment(String market, Instant instant) {
        return moment(marketService.require(market), instant);
    }

    String momentFor(UUID organisationId, Instant instant) {
        return moment(marketService.require(organisationMarketService.of(organisationId)), instant);
    }

    private static String moment(Market market, Instant instant) {
        return MOMENT.withZone(market.timeZone()).format(instant);
    }
}
