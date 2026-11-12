package com.poshanai.identity;

import java.util.List;

/**
 * The authenticated caller as the services see it: plain data taken from the validated token, with no
 * dependency on the web or security framework. Built only at the web edge, never from request parameters
 * or bodies.
 */
public record CurrentUser(String subject, String email, String displayName, List<String> roles) {

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean isIdentifiable() {
        return subject != null && !subject.isBlank() && email != null && !email.isBlank();
    }

    /** The name to show: the display name, or the email when the identity provider sent none. */
    public String nameOrEmail() {
        return displayName == null || displayName.isBlank() ? email : displayName;
    }
}
