package com.poshanai.offering;

import com.poshanai.partner.NutritionistView;
import java.util.UUID;

/** @param educationalOnly always true: said in the data so that no screen can forget to say it */
public record ReferenceView(
        UUID id,
        ContentStatus status,
        String title,
        String creator,
        String link,
        String description,
        boolean educationalOnly,
        NutritionistView sharedBy) {}
