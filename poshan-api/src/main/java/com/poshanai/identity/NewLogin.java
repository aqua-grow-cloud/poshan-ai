package com.poshanai.identity;

/** The details of a login to create. The password is never part of the text form of this object. */
public record NewLogin(String email, String firstName, String lastName, String password) {

    @Override
    public String toString() {
        return "NewLogin[password hidden]";
    }
}
