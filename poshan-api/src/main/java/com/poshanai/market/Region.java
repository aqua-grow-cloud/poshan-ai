package com.poshanai.market;

import java.util.List;

/**
 * A state of a country.
 *
 * @param code its number in tax papers; tax numbers from there begin with it
 * @param taxShares the taxes on a sale inside this state, where they differ from the rest of the country; else null
 */
public record Region(String name, String code, List<String> taxShares) {}
