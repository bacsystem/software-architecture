package com.example.bank.accounts.domain;

import java.util.Objects;

/** Solicitante: quien pide abrir una cuenta. Si se abre, pasa a ser su titular. */
public record Applicant(AccountHolder holder, boolean suspended) {

    public Applicant {
        Objects.requireNonNull(holder);
    }
}
