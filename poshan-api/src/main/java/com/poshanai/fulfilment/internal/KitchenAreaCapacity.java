package com.poshanai.fulfilment.internal;

import com.poshanai.ordering.AreaCapacity;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Tells the checkout whether the kitchens of an area can still cook for more customers. */
@Component
@RequiredArgsConstructor
class KitchenAreaCapacity implements AreaCapacity {

    private final KitchenLoads kitchenLoads;

    @Override
    @Transactional(readOnly = true)
    public boolean hasRoom(UUID areaId, LocalDate serviceDate, long portions) {
        return kitchenLoads.inArea(areaId, FulfilmentClock.productionDate(serviceDate)).stream()
                        .filter(KitchenLoad::isMayWork)
                        .mapToLong(KitchenLoad::getUsable)
                        .sum()
                >= portions;
    }
}
