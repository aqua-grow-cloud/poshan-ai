package com.poshanai.family;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * What a visitor may learn from a join link before signing up. The family and the wording version the new
 * member must accept are given only for a valid link.
 */
public record JoinPreviewView(
        JoinLinkStatus status,
        @Schema(nullable = true) String familyName,
        @Schema(nullable = true) FamilyRole role,
        @Schema(nullable = true) String declarationVersion) {}
