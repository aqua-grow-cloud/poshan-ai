package com.poshanai.customer;

import java.util.Optional;

/** Finds an address on the map. Empty when it does not exist; throws when nobody can say right now. */
public interface AddressLookup {

    Optional<Coordinates> locate(String street, String houseNumber, String postcode, String city);
}
