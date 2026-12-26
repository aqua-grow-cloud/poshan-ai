package com.poshanai.market.api;

import com.poshanai.market.MarketService;
import com.poshanai.market.MarketView;
import com.poshanai.platform.ConditionalOnCommercial;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnCommercial
@RequiredArgsConstructor
class MarketController {

    private final MarketService marketService;

    /** For visitors as well: prices cannot be shown without them. */
    @GetMapping("/api/v1/markets")
    List<MarketView> markets() {
        return marketService.views();
    }
}
