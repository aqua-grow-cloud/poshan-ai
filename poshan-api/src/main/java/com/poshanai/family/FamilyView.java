package com.poshanai.family;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

public record FamilyView(
        UUID id, String name, @Schema(nullable = true) String description) {}
