package com.poshanai.notification;

/** Hands one mail to the mail system. Throws when it was not accepted, so that it is tried again. */
public interface Mailer {

    void send(Mail mail);
}
