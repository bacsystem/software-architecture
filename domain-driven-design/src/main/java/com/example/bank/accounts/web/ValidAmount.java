package com.example.bank.accounts.web;

import com.example.bank.accounts.domain.Money;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Pattern;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Importe en texto, mayor que 0 y sin redondeos. */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
@Pattern(regexp = Money.PATTERN, message = ValidAmount.MESSAGE)
@interface ValidAmount {

    String MESSAGE = "Debe ser mayor que 0, con 12 enteros y 2 decimales como máximo";

    String message() default MESSAGE;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
