package com.poshanai.identity;

/**
 * Versions of the consent wordings shown by the web app. Change a version whenever its wording changes,
 * so everyone has to consent again.
 */
public final class ConsentTexts {

    public static final String NO_ALLERGY_DECLARATION_VERSION = "2026-11-v1";

    /** Terms of the commercial service. The wording itself needs legal review before launch. */
    public static final String CUSTOMER_TERMS_VERSION = "2026-12-draft1";

    public static final String PARTNER_TERMS_VERSION = "2026-12-draft1";

    private ConsentTexts() {}

    public static boolean isCurrentNoAllergyDeclaration(String textVersion) {
        return NO_ALLERGY_DECLARATION_VERSION.equals(textVersion);
    }
}
