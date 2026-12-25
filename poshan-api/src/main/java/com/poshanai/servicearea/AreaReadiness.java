package com.poshanai.servicearea;

import java.util.List;
import java.util.UUID;

/** Whether enough partners serve an area for it to open. Answered by the module that knows the partners. */
public interface AreaReadiness {

    /** What is still missing, in words for staff; empty when the area may open. */
    List<String> missingFor(UUID areaId);
}
