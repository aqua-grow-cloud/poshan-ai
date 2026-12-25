package com.poshanai.ordering;

import java.time.LocalDate;
import java.util.UUID;

/** Whether the kitchens of an area can cook more. Implemented by the module that knows kitchens' capacity. */
public interface AreaCapacity {

    /** @param portions already ordered for this day plus the new ones */
    boolean hasRoom(UUID areaId, LocalDate serviceDate, long portions);
}
