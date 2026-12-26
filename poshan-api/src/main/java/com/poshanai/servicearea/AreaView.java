package com.poshanai.servicearea;

import java.util.List;
import java.util.UUID;

public record AreaView(
        UUID id, String market, String name, String timeZone, AreaStatus status, List<String> postcodes) {}
