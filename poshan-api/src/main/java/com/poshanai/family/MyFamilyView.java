package com.poshanai.family;

import java.util.UUID;

/** The caller's own family and their role in it. */
public record MyFamilyView(UUID id, String name, FamilyRole role) {}
