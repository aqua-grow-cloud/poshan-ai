package com.poshanai.notification;

/** A plain-text email. The text can hold a secret link, so it is never part of the text form of this object. */
public record Mail(String to, String subject, String text) {

    @Override
    public String toString() {
        return "Mail[hidden]";
    }
}
