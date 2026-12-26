package com.poshanai.market;

/**
 * Where something is. {@link Market#check} says whether it is complete there, {@link Market#lines} how it is written.
 *
 * @param houseNumber in some countries the flat and the building
 * @param region the state, or null in countries whose addresses have none
 */
public record PostalAddress(String street, String houseNumber, String postcode, String city, String region) {

    @Override
    public String toString() {
        return "PostalAddress[hidden]";
    }
}
