package com.poshanai.identity;

/** A filled-in sign-up form. The password is never part of the text form of this object. */
public record RegisterCommand(
        String firstName,
        String lastName,
        String email,
        String password,
        boolean adult,
        String market,
        String termsVersion,
        boolean marketing) {

    @Override
    public String toString() {
        return "RegisterCommand[hidden]";
    }
}
