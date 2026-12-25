package com.poshanai.partner;

public enum Vehicle {
    BICYCLE,
    MOTORCYCLE,
    CAR,
    VAN;

    boolean needsLicence() {
        return this != BICYCLE;
    }
}
