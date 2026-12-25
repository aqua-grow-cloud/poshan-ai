package com.poshanai.customer;

public record AddressInput(
        String recipientName,
        String street,
        String houseNumber,
        String postcode,
        String city,
        String phone,
        String instructions,
        boolean unattendedAllowed) {}
