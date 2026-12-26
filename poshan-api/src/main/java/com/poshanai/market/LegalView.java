package com.poshanai.market;

/**
 * Everything a country wants people to be able to read about us.
 *
 * @param seller who sells there, as it stands on invoices
 * @param companyDetails what else has to be said about the company, for example who represents it and its register
 * @param customerCare how to reach us
 * @param complaintsContact who answers complaints; in India the grievance officer with name and designation
 */
public record LegalView(
        String market,
        String seller,
        String companyDetails,
        String customerCare,
        String complaintsContact,
        LegalText customerTerms,
        LegalText partnerTerms,
        LegalText privacy) {}
