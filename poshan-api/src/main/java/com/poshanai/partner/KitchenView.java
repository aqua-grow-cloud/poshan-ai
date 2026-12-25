package com.poshanai.partner;

import java.util.Set;
import java.util.UUID;

public record KitchenView(
        UUID id,
        UUID organisationId,
        String name,
        String street,
        String houseNumber,
        String postcode,
        String city,
        String phone,
        String facilities,
        UUID areaId,
        Set<String> allergens) {}
