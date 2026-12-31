package com.example.bank.cards.domain;

/** Por qué una tarjeta está bloqueada. Pueden coexistir. */
public enum BlockReason {
    CARDHOLDER_REQUEST,
    ACCOUNT_FROZEN
}
