package com.poshanai.family;

/** A join link that was just created or renewed. The token exists only here; it is never stored in clear. */
public record IssuedInvitation(InvitationView invitation, String token) {}
