package com.example.bank.shared;

/** Regla de negocio de un contexto. Cada contexto declara las suyas en un enum. */
public interface BusinessRule {

    /** Código estable que recibe quien usa la API. */
    String name();

    String message();
}
