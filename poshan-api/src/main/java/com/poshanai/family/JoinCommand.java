package com.poshanai.family;

/** The join form as submitted. The text form hides everything: it holds a password and a link secret. */
public record JoinCommand(
        String token, String firstName, String lastName, String email, String password, String declarationVersion) {

    @Override
    public String toString() {
        return "JoinCommand[hidden]";
    }
}
