package com.poshanai.family.api;

import com.poshanai.family.InvitationView;
import com.poshanai.family.IssuedInvitation;
import com.poshanai.platform.PoshanProperties;

/** A join link as shown to the admin right after creating or renewing it. The URL is shown only this once. */
record InvitationLinkResponse(InvitationView invitation, String joinUrl) {

    static InvitationLinkResponse of(IssuedInvitation issued, PoshanProperties poshanProperties) {
        return new InvitationLinkResponse(
                issued.invitation(), poshanProperties.appBaseUrl() + "/join/" + issued.token());
    }
}
