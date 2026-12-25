package com.poshanai.fulfilment;

import java.util.UUID;

public record TracedLot(UUID ingredientId, String ingredient, String supplier, String lotNo) {}
