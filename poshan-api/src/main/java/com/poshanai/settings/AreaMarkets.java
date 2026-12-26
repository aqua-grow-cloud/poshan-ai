package com.poshanai.settings;

import java.util.UUID;

/** Which market an area belongs to. Answered by the module that knows the areas. */
public interface AreaMarkets {

    String of(UUID areaId);
}
