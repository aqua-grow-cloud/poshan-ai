package com.poshanai.offering;

import com.poshanai.partner.NutritionistView;
import java.time.Instant;
import java.util.UUID;

/** @param overdue waiting for more than three working days */
public record ReviewItemView(
        ContentKind kind, UUID id, String title, NutritionistView author, Instant submittedAt, boolean overdue) {}
