package com.poshanai.partner;

import com.poshanai.market.PostalAddress;
import java.util.Set;

public record NewKitchen(
        String name, PostalAddress place, String phone, String facilities, Set<HandledAllergen> allergens) {}
