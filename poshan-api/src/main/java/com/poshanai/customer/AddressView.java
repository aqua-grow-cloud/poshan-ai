package com.poshanai.customer;

import java.time.LocalDate;

/** @param verified found on the map; an unverified address can be saved but not ordered to */
public record AddressView(
        String recipientName,
        String street,
        String houseNumber,
        String postcode,
        String city,
        String phone,
        String instructions,
        boolean unattendedAllowed,
        boolean verified,
        boolean covered,
        LocalDate validFromWeek) {}
