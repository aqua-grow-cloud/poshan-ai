package com.poshanai.market.api;

import com.poshanai.market.LegalTexts;
import com.poshanai.market.LegalView;
import com.poshanai.market.MarketService;
import com.poshanai.market.MarketView;
import com.poshanai.platform.ConditionalOnCommercial;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnCommercial
@RequiredArgsConstructor
class MarketController {

    private final MarketService marketService;
    private final LegalTexts legalTexts;

    /** For visitors as well: prices cannot be shown without them. */
    @GetMapping("/api/v1/markets")
    List<MarketView> markets() {
        return marketService.views();
    }

    /** For everybody and for closed countries too, so that the texts can be checked before a country opens. */
    @GetMapping("/api/v1/markets/{market}/legal")
    LegalView legal(@PathVariable String market) {
        return legalTexts.view(market);
    }
}
