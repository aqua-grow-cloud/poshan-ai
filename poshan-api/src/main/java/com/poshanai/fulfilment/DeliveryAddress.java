package com.poshanai.fulfilment;

import java.util.List;

/**
 * Shown to the driver from acceptance until some hours after the delivery (BR-27).
 *
 * @param lines the address as it is written in its country, without the name
 */
public record DeliveryAddress(
        String recipientName, List<String> lines, String phone, String instructions, boolean unattendedAllowed) {}
