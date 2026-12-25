package com.poshanai.fulfilment;

import com.poshanai.catalogue.Allergen;
import java.util.Set;

public record SubstituteView(String replaced, String substitute, Set<Allergen> addedAllergens) {}
