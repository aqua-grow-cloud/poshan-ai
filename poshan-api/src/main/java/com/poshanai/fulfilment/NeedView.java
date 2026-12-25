package com.poshanai.fulfilment;

import java.util.UUID;

/** @param gramsWithWaste what to buy, including the allowance for waste */
public record NeedView(UUID ingredientId, String name, int grams, int gramsWithWaste) {}
