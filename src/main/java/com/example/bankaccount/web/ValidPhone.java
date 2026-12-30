package com.example.bankaccount.web;

import com.example.bankaccount.domain.PersonalData;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Celular ya normalizado. Con @Pattern, OpenAPI publicaría ese formato y no el que admite la API. */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidPhone.Validator.class)
@interface ValidPhone {

    /** Formato de entrada, para OpenAPI: el prefijo, los espacios y los guiones son opcionales. */
    String INPUT_PATTERN = "^\\s*(\\+51)?[\\s-]*9([\\s-]*[0-9]){8}\\s*$";

    String message() default "Debe ser un celular peruano de 9 dígitos que empiece por 9";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<ValidPhone, String> {

        /** Un celular ausente ya tiene su propio error. */
        @Override
        public boolean isValid(String phone, ConstraintValidatorContext context) {
            return phone == null || phone.matches(PersonalData.PHONE_PATTERN);
        }
    }
}
