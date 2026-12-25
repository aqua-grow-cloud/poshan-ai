package com.poshanai.partner;

import java.util.EnumSet;
import java.util.Set;

public enum DocumentType {
    QUALIFICATION,
    FOOD_BUSINESS_REGISTRATION,
    HYGIENE_PLAN,
    INSURANCE,
    STAFF_INSTRUCTION,
    IDENTITY,
    DRIVING_LICENCE,
    COOLING_EQUIPMENT,
    OTHER;

    /** What has to be on file, checked and current before a partner gets work. */
    public static Set<DocumentType> mandatoryFor(OrganisationType type, Vehicle vehicle) {
        return switch (type) {
            case NUTRITIONIST -> EnumSet.of(QUALIFICATION);
            case KITCHEN -> EnumSet.of(FOOD_BUSINESS_REGISTRATION, HYGIENE_PLAN, INSURANCE, STAFF_INSTRUCTION);
            case DELIVERY -> {
                Set<DocumentType> documents = EnumSet.of(IDENTITY, INSURANCE, COOLING_EQUIPMENT);
                if (vehicle != null && vehicle.needsLicence()) {
                    documents.add(DRIVING_LICENCE);
                }
                yield documents;
            }
        };
    }
}
