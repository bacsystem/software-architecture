package com.example.bank.shared.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Errores que puede devolver una operación, además de {@link #VALIDATION_ERROR}. OpenApiErrors los añade a la
 * documentación. Son textos para que las piezas comunes no conozcan los códigos de cada contexto.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiErrors {

    String VALIDATION_ERROR = "VALIDATION_ERROR";
    String TEMPORARILY_UNAVAILABLE = "TEMPORARILY_UNAVAILABLE";

    /** Códigos que responden 404. */
    String[] notFound() default {};

    /** Códigos de reglas de negocio, que responden 422. */
    String[] rules() default {};

    /** La operación bloquea filas y puede responder 503. */
    boolean locks() default false;
}
