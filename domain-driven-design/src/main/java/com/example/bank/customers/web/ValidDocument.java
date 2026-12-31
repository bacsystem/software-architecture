package com.example.bank.customers.web;

import com.example.bank.customers.domain.DocumentType;
import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.Arrays;

/** El número debe tener el formato de su tipo de documento. Asigna el error a documentNumber. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ValidDocument.Validator.class)
@interface ValidDocument {

    String message() default "No tiene el formato de su tipo de documento";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<ValidDocument, CreateCustomerRequest> {

        /** Un tipo no válido o un número ausente ya tienen su propio error. */
        @Override
        public boolean isValid(CreateCustomerRequest request, ConstraintValidatorContext context) {
            boolean valid = request.documentNumber() == null || Arrays.stream(DocumentType.values())
                    .filter(type -> type.name().equals(request.documentType()))
                    .allMatch(type -> type.accepts(request.documentNumber()));
            if (!valid) {
                context.disableDefaultConstraintViolation();
                context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                        .addPropertyNode("documentNumber")
                        .addConstraintViolation();
            }
            return valid;
        }
    }
}
