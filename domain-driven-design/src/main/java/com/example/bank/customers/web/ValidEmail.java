package com.example.bank.customers.web;

import com.example.bank.customers.domain.EmailAddress;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Correo ya sin espacios alrededor. Cada regla incumplida da su propio mensaje. */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = {})
@Email(message = ValidEmail.MESSAGE)
// @Email acepta la cadena vacía y los sustitutos Unicode sueltos.
@Pattern(regexp = EmailAddress.ALLOWED_CHARACTERS, message = ValidEmail.MESSAGE)
@Size(max = EmailAddress.MAX_LENGTH, message = "Admite {max} caracteres como máximo")
@interface ValidEmail {

    String MESSAGE = "Debe ser un correo válido";

    String message() default MESSAGE;

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
