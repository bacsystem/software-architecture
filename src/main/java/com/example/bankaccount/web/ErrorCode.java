package com.example.bankaccount.web;

import org.springframework.http.HttpStatus;

/** Códigos de error que documenta OpenAPI. */
enum ErrorCode {
    VALIDATION_ERROR(HttpStatus.BAD_REQUEST),
    ACCOUNT_NOT_FOUND(HttpStatus.NOT_FOUND),
    CARD_NOT_FOUND(HttpStatus.NOT_FOUND),
    CUSTOMER_NOT_FOUND(HttpStatus.NOT_FOUND),
    INSUFFICIENT_FUNDS(HttpStatus.UNPROCESSABLE_CONTENT),
    CURRENCY_MISMATCH(HttpStatus.UNPROCESSABLE_CONTENT),
    SAME_ACCOUNT_TRANSFER(HttpStatus.UNPROCESSABLE_CONTENT),
    ACTIVE_CARD_EXISTS(HttpStatus.UNPROCESSABLE_CONTENT),
    CARD_CANCELLED(HttpStatus.UNPROCESSABLE_CONTENT),
    CUSTOMER_ALREADY_EXISTS(HttpStatus.UNPROCESSABLE_CONTENT);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    HttpStatus status() {
        return status;
    }
}
