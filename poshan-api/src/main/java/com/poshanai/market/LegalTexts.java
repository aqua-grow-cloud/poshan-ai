package com.poshanai.market;

import com.poshanai.platform.InvalidInputException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

/**
 * The legal texts of each country, from {@code resources/legal/<country>/<document>-<version>.txt}. The settings say
 * which version counts. A file never changes once people could agree to it: new words are a new file with a new version,
 * so that we can always show what somebody agreed to. A missing file stops the start.
 */
@Service
public class LegalTexts {

    private final MarketService marketService;
    private final Map<String, Map<LegalDocument, LegalText>> current = new HashMap<>();

    LegalTexts(MarketService marketService) {
        this.marketService = marketService;
        for (Market market : marketService.all()) {
            Map<LegalDocument, LegalText> texts = new EnumMap<>(LegalDocument.class);
            for (LegalDocument document : LegalDocument.values()) {
                texts.put(document, read(market.code(), document, market.legal().version(document)));
            }
            current.put(market.code(), texts);
        }
    }

    public LegalText current(String market, LegalDocument document) {
        return current.get(marketService.require(market).code()).get(document);
    }

    /** Nobody can agree to words they were not shown. */
    public void requireCurrent(String market, LegalDocument document, String version) {
        if (!current(market, document).version().equals(version)) {
            throw new InvalidInputException("The terms have changed. Reload the page and read them again.");
        }
    }

    public LegalView view(String code) {
        Market market = marketService.require(code);
        return new LegalView(
                code,
                market.seller(),
                market.legal().companyDetails(),
                market.legal().customerCare(),
                market.legal().complaintsContact(),
                current(code, LegalDocument.CUSTOMER_TERMS),
                current(code, LegalDocument.PARTNER_TERMS),
                current(code, LegalDocument.PRIVACY));
    }

    private static LegalText read(String market, LegalDocument document, String version) {
        String name = document.name().toLowerCase(Locale.ROOT).replace('_', '-');
        try {
            String text = new ClassPathResource("legal/" + market + "/" + name + "-" + version + ".txt")
                    .getContentAsString(StandardCharsets.UTF_8);
            return new LegalText(market + "-" + version, version.contains("draft"), text.strip());
        } catch (IOException missing) {
            throw new UncheckedIOException(missing);
        }
    }
}
