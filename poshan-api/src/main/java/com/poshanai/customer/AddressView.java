package com.poshanai.customer;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;

/**
 * @param lines the address as it is written in its country, without the name
 * @param verified found on the map; an unverified address can be saved but not ordered to
 */
public record AddressView(
        String market,
        String recipientName,
        String street,
        String houseNumber,
        String postcode,
        String city,
        @Schema(nullable = true) String region,
        List<String> lines,
        String phone,
        String instructions,
        boolean unattendedAllowed,
        boolean verified,
        boolean covered,
        LocalDate validFromWeek) {}
