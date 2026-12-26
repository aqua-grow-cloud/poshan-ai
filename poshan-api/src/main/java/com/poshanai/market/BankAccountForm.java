package com.poshanai.market;

/** What we need to know to pay a partner. */
public enum BankAccountForm {
    IBAN,
    /** An account number, and the IFSC of the bank's branch. */
    ACCOUNT_AND_IFSC
}
