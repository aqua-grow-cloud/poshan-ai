package com.poshanai.fulfilment;

/** Shown to the driver from acceptance until some hours after the delivery (BR-27). */
public record DeliveryAddress(
        String recipientName,
        String street,
        String houseNumber,
        String postcode,
        String city,
        String phone,
        String instructions,
        boolean unattendedAllowed) {}
