package com.poshanai.family.internal;

/** Stored status of a join link. "Expired" is not stored: see {@code FamilyInvitation#stateAt}. */
public enum InvitationStatus {
    PENDING,
    ACCEPTED,
    REVOKED
}
