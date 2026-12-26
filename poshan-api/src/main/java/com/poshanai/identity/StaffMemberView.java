package com.poshanai.identity;

import java.util.Set;
import java.util.UUID;

/** Somebody with staff permissions, as the platform operator sees them. Permissions are given by email address. */
public record StaffMemberView(UUID userId, String name, String email, Set<StaffPermission> permissions) {}
