package com.poshanai.identity;

/**
 * Versions of the consent wordings shown by the web app. Change a version whenever its wording changes,
 * so everyone has to consent again. The terms of the commercial service are in {@link com.poshanai.market.LegalTexts}.
 */
public final class ConsentTexts {

    public static final String NO_ALLERGY_DECLARATION_VERSION = "2026-11-v1";

    private ConsentTexts() {}

    public static boolean isCurrentNoAllergyDeclaration(String textVersion) {
        return NO_ALLERGY_DECLARATION_VERSION.equals(textVersion);
    }
}
