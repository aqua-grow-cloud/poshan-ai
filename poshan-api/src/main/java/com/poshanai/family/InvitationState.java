package com.poshanai.family;

/** What a join link is right now. EXPIRED is derived from the clock, it is never stored. */
public enum InvitationState {
    PENDING,
    EXPIRED,
    ACCEPTED,
    REVOKED
}
