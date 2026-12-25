package com.poshanai.fulfilment;

import java.util.List;

/**
 * @param gaps work with the same ingredient from the same kitchens and days for which no lot was recorded, so it may
 *     contain this lot too
 */
public record LotTrace(boolean recalled, List<TracedMeal> meals, List<String> gaps) {}
