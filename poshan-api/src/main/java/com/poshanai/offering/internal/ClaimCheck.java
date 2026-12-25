package com.poshanai.offering.internal;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Finds health claims that need legal approval, which nothing has yet (BR-11). A plain word list in English and
 * German: it catches the usual wordings, and a person reviews every text as well.
 */
public final class ClaimCheck {

    private static final Pattern CLAIM = Pattern.compile(
            "\\b(detox\\w*|entgift\\w*|entschlack\\w*|toxins?|giftstoffe?|cures?|curing|heals?|healing|heilt|heilen\\w*|"
                    + "heilung|treats (?!for|and|to|with)|treatment|behandelt|prevents?|verhindert|medicinal|medizinisch\\w*|"
                    + "fat[- ]?burn\\w*|fettverbrenn\\w*|anti[- ]?cancer|lowers? (?:your )?(?:blood|cholesterol)\\w*|"
                    + "senkt (?:den |das )?(?:blut|cholesterin)\\w*)\\b",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);

    private ClaimCheck() {}

    /** The words that make a claim, as they stand in the text. */
    public static List<String> claimsIn(String text) {
        return CLAIM.matcher(text)
                .results()
                .map(result -> result.group())
                .distinct()
                .toList();
    }
}
