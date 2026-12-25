package com.poshanai.partner.internal;

import com.poshanai.platform.InvalidInputException;
import java.util.Locale;
import java.util.regex.Pattern;

/** Checks the form and the check digits of an account number; whether the account exists is known only to the bank. */
public final class Iban {

    private static final Pattern FORM = Pattern.compile("[A-Z]{2}\\d{2}[A-Z0-9]{11,30}");

    private Iban() {}

    public static String clean(String input) {
        String iban = input.replace(" ", "").toUpperCase(Locale.ROOT);
        if (!FORM.matcher(iban).matches() || remainder(iban) != 1) {
            throw new InvalidInputException("This IBAN is not valid.");
        }
        return iban;
    }

    private static int remainder(String iban) {
        int remainder = 0;
        for (char symbol : (iban.substring(4) + iban.substring(0, 4)).toCharArray()) {
            int value = Character.digit(symbol, 36);
            remainder = (value > 9 ? remainder * 100 + value : remainder * 10 + value) % 97;
        }
        return remainder;
    }
}
