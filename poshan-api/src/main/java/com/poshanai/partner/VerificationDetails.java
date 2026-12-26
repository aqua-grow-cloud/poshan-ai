package com.poshanai.partner;

/** What a partner states about themselves. Fields that do not fit the kind of partner stay null. */
public record VerificationDetails(
        String legalName,
        String taxNumber,
        String salesTaxNumber,
        String iban,
        String accountNumber,
        String bankCode,
        String foodLicence,
        String publicTitle,
        String qualification,
        String issuer,
        Vehicle vehicle,
        boolean insulatedTransport) {

    @Override
    public String toString() {
        return "VerificationDetails[hidden]";
    }
}
