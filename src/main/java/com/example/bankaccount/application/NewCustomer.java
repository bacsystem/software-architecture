package com.example.bankaccount.application;

import com.example.bankaccount.domain.DocumentType;

/** Datos de un alta, ya normalizados y validados. */
public record NewCustomer(DocumentType documentType, String documentNumber, String firstNames, String lastNames,
        String phone, String email) {

    /** Sin datos personales, para que no lleguen al log. */
    @Override
    public String toString() {
        return "NewCustomer[documentType=" + documentType + "]";
    }
}
