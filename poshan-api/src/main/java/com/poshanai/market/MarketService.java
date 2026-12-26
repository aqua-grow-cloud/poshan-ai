package com.poshanai.market;

import com.poshanai.platform.InvalidInputException;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

/** The markets of this installation, as they are configured. */
@Service
@EnableConfigurationProperties(MarketProperties.class)
public class MarketService {

    private final List<Market> markets;

    MarketService(MarketProperties marketProperties) {
        this.markets = marketProperties.markets().entrySet().stream()
                .map(entry -> new Market(
                        entry.getKey(),
                        entry.getValue().name(),
                        entry.getValue().currency(),
                        entry.getValue().timeZone(),
                        entry.getValue().postcodeName(),
                        entry.getValue().postcodePattern(),
                        entry.getValue().postcodeExample(),
                        entry.getValue().toRegions(),
                        entry.getValue().addressForm(),
                        entry.getValue().bankAccount(),
                        entry.getValue().highestPriceCents(),
                        entry.getValue().paymentNotice(),
                        entry.getValue().foodLicence() == null
                                ? null
                                : entry.getValue().foodLicence().toFoodLicence(),
                        entry.getValue().vegetarianMark(),
                        entry.getValue().eggsVegetarian(),
                        Map.copyOf(entry.getValue().allergens()),
                        entry.getValue().tax().toTax(),
                        entry.getValue().sellerOnInvoices(),
                        entry.getValue().sellerRegion(),
                        entry.getValue().partnerTaxNumber().toRule(),
                        entry.getValue().partnerSalesTaxNumber() == null
                                ? null
                                : entry.getValue().partnerSalesTaxNumber().toRule(),
                        entry.getValue().toLegal(),
                        entry.getValue().open()))
                .sorted(Comparator.comparing(Market::code))
                .toList();
    }

    public List<Market> all() {
        return markets;
    }

    public List<MarketView> views() {
        return markets.stream()
                .map(market -> new MarketView(
                        market.code(),
                        market.name(),
                        market.currency().getCurrencyCode(),
                        market.timeZone().getId(),
                        market.postcodeName(),
                        market.postcodePattern().pattern(),
                        market.postcodeExample(),
                        market.regions().stream().map(Region::name).toList(),
                        market.addressForm(),
                        market.bankAccount(),
                        market.paymentNotice().toHours(),
                        market.foodLicence(),
                        market.vegetarianMark(),
                        new TreeMap<>(market.allergens()),
                        market.tax().name(),
                        market.tax().rates(),
                        market.partnerTaxNumber(),
                        market.partnerSalesTaxNumber(),
                        market.open()))
                .toList();
    }

    /** The market somebody asked for. */
    public Market require(String code) {
        return find(code).orElseThrow(() -> new InvalidInputException("We do not work in this country."));
    }

    /** False as well for a market that is no longer configured. */
    public boolean isOpen(String code) {
        return find(code).filter(Market::open).isPresent();
    }

    /** The stricter answer for a market that is no longer configured. */
    public boolean eggsAreVegetarian(String code) {
        return find(code).filter(Market::eggsVegetarian).isPresent();
    }

    private Optional<Market> find(String code) {
        return markets.stream().filter(market -> market.code().equals(code)).findFirst();
    }
}
