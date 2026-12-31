package com.example.bank.accounts;

import java.util.UUID;

/** Lo que otros contextos pueden saber de una cuenta. Sin saldo ni motivos de congelamiento. */
public record AccountSummary(UUID id, String holderName, Standing standing) {

    public enum Standing {
        ACTIVE,
        FROZEN,
        CLOSED
    }

    /** Sin el titular, para que no llegue al log. */
    @Override
    public String toString() {
        return "AccountSummary[id=" + id + ", standing=" + standing + "]";
    }
}
