package com.poshanai.partner.internal;

import com.poshanai.market.BankAccountForm;
import com.poshanai.platform.InvalidInputException;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Where a partner is paid: an IBAN, or an account number with the code of the bank's branch. Only the form is checked;
 * whether the account exists is known only to the bank.
 */
public record BankAccount(String iban, String accountNumber, String bankCode) {

    private static final Pattern ACCOUNT_NUMBER = Pattern.compile("[0-9]{9,18}");
    /** Four letters for the bank, a zero, and six characters for the branch. */
    private static final Pattern IFSC = Pattern.compile("[A-Z]{4}0[A-Z0-9]{6}");

    /** The account as we keep it, if it is of the kind that is used there. */
    public BankAccount check(BankAccountForm form) {
        return switch (form) {
            case IBAN -> {
                if (iban == null || accountNumber != null || bankCode != null) {
                    throw new InvalidInputException("We need your IBAN to pay you.");
                }
                yield new BankAccount(Iban.clean(iban), null, null);
            }
            case ACCOUNT_AND_IFSC -> {
                if (iban != null || accountNumber == null || bankCode == null) {
                    throw new InvalidInputException(
                            "We need your account number and the IFSC of your bank to pay you.");
                }
                yield new BankAccount(
                        null,
                        matching(ACCOUNT_NUMBER, accountNumber, "An account number has 9 to 18 digits."),
                        matching(IFSC, bankCode, "This IFSC is not valid. It looks like SBIN0001234."));
            }
        };
    }

    private static String matching(Pattern pattern, String input, String otherwise) {
        String clean = input.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        if (!pattern.matcher(clean).matches()) {
            throw new InvalidInputException(otherwise);
        }
        return clean;
    }

    @Override
    public String toString() {
        return "BankAccount[hidden]";
    }
}
