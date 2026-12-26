package com.poshanai.customer;

import com.poshanai.market.PostalAddress;

/** @param market the country the address is in */
public record AddressInput(
        String market,
        String recipientName,
        PostalAddress place,
        String phone,
        String instructions,
        boolean unattendedAllowed) {}
