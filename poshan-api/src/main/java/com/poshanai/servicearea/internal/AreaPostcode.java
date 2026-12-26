package com.poshanai.servicearea.internal;

import jakarta.persistence.Embeddable;

/** The market is always the one of the area; it is part of the key because countries can share a postcode. */
@Embeddable
record AreaPostcode(String market, String postcode) {}
