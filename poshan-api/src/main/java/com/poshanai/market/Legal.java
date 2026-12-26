package com.poshanai.market;

/**
 * Which legal texts count in a country, and whom people there can turn to.
 *
 * @param customerTerms the version of the terms for customers; the others alike
 */
public record Legal(
        String customerTerms,
        String partnerTerms,
        String privacy,
        String companyDetails,
        String customerCare,
        String complaintsContact) {

    String version(LegalDocument document) {
        return switch (document) {
            case CUSTOMER_TERMS -> customerTerms;
            case PARTNER_TERMS -> partnerTerms;
            case PRIVACY -> privacy;
        };
    }
}
