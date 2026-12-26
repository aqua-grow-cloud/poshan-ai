package com.poshanai.ordering;

import java.time.Instant;

/** What the customer needs to know while the food is on its way. */
public record OnTheWay(String market, String driver, Instant expectedAt, String handoverCode) {}
