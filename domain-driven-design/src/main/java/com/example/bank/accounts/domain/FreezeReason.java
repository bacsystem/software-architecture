package com.example.bank.accounts.domain;

/** Por qué una cuenta está congelada. Pueden coexistir. */
public enum FreezeReason {
    HOLDER_SUSPENDED,
    BANK_ORDER
}
