package com.poshanai.identity;

import java.util.UUID;

/** The caller's application account, as other modules see it. */
public record AccountView(UUID id, String subject, String email, String displayName, boolean operator) {}
