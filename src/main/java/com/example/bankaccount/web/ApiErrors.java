package com.example.bankaccount.web;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Errores que puede devolver una operación. OpenApiErrors los añade a la documentación. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@interface ApiErrors {

    ErrorCode[] value();
}
