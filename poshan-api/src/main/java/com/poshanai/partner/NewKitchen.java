package com.poshanai.partner;

import java.util.Set;

public record NewKitchen(
        String name,
        String street,
        String houseNumber,
        String postcode,
        String city,
        String phone,
        String facilities,
        Set<HandledAllergen> allergens) {}
