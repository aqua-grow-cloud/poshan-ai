package com.poshanai.family;

/** What a visitor may learn from a join link before signing up. The family is named only for a valid link. */
public record JoinPreviewView(JoinLinkStatus status, String familyName, FamilyRole role) {}
