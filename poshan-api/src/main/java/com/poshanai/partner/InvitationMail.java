package com.poshanai.partner;

/** What the invitation mail needs. The token exists only here and in the mail. */
public record InvitationMail(String email, String organisationName, String token) {

    @Override
    public String toString() {
        return "InvitationMail[hidden]";
    }
}
