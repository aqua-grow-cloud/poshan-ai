package com.poshanai.servicearea;

import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.internal.Area;
import com.poshanai.servicearea.internal.AreaRepository;
import com.poshanai.settings.AreaMarkets;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
class AreaMarketLookup implements AreaMarkets {

    private final AreaRepository areaRepository;

    @Override
    @Transactional(readOnly = true)
    public String of(UUID areaId) {
        return areaRepository
                .findById(areaId)
                .map(Area::getMarket)
                .orElseThrow(() -> new ResourceNotFoundException("This area does not exist."));
    }
}
