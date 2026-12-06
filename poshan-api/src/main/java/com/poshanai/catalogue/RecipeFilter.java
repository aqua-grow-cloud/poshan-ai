package com.poshanai.catalogue;

import java.util.UUID;

/**
 * What a family may narrow the recipe list by. Every part is optional.
 *
 * @param text part of the name
 * @param cuisine exact cuisine, ignoring case
 * @param maxMinutes preparation plus cooking time at most this long
 * @param categoryId a category: recipes in it or anywhere below it
 */
public record RecipeFilter(String text, String cuisine, DietTag diet, Integer maxMinutes, UUID categoryId) {}
