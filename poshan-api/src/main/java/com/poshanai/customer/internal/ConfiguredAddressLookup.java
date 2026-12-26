package com.poshanai.customer.internal;

import com.poshanai.customer.AddressLookup;
import com.poshanai.customer.Coordinates;
import com.poshanai.market.PostalAddress;
import com.poshanai.platform.ExternalServiceException;
import com.poshanai.platform.PoshanProperties;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Stands in until an address service is chosen. Switched off it can never confirm an address, so nothing can be
 * ordered; {@code fake} accepts every well-formed address and is for development and tests only.
 */
@Component
@RequiredArgsConstructor
class ConfiguredAddressLookup implements AddressLookup {

    private final PoshanProperties poshanProperties;

    @Override
    public Optional<Coordinates> locate(String market, PostalAddress address) {
        if (poshanProperties.commercial().addressLookup() != PoshanProperties.Commercial.AddressLookup.FAKE) {
            throw new ExternalServiceException("No address service is configured.");
        }
        if (address.street().toLowerCase(Locale.ROOT).startsWith("unknown")) {
            return Optional.empty();
        }
        return Optional.of(new Coordinates(
                new BigDecimal("48." + address.postcode()),
                new BigDecimal("9." + new StringBuilder(address.postcode()).reverse())));
    }
}
