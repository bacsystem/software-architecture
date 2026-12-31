package com.example.bank.shared.web;

import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.NotFoundException;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.databind.exc.MismatchedInputException;

/** Traduce los errores a application/problem+json con un campo "code" estable. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    private static final String INVALID_FORMAT = "Formato no válido";

    record FieldProblem(String field, String message) {
    }

    @ExceptionHandler
    ProblemDetail handleNotFound(NotFoundException e) {
        return problem(HttpStatus.NOT_FOUND, e.code(), e.getMessage());
    }

    @ExceptionHandler
    ProblemDetail handleBusinessRule(BusinessRuleException e) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, e.rule().name(), e.getMessage());
    }

    /** Espera agotada por una fila bloqueada o interbloqueo: la transacción ya se revirtió y se puede repetir. */
    @ExceptionHandler
    ProblemDetail handleLockFailure(PessimisticLockingFailureException e) {
        log.warn("No se obtuvo un bloqueo a tiempo: {}", e.getClass().getSimpleName());
        return temporarilyUnavailable();
    }

    /** Sin conexión con la base, o con todas ocupadas: la operación no llegó a empezar. */
    @ExceptionHandler
    ProblemDetail handleMissingConnection(CannotCreateTransactionException e) {
        log.error("No se pudo abrir una transacción", e);
        return temporarilyUnavailable();
    }

    private static ProblemDetail temporarilyUnavailable() {
        return problem(HttpStatus.SERVICE_UNAVAILABLE, ApiErrors.TEMPORARILY_UNAVAILABLE,
                "La operación no se pudo completar ahora; vuelve a intentarlo");
    }

    @ExceptionHandler
    ProblemDetail handleUnexpected(Exception e) {
        log.error("Error inesperado", e);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Error interno");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationError(e.getBindingResult().getFieldErrors().stream()
                .map(error -> new FieldProblem(error.getField(), error.getDefaultMessage()))
                .distinct()
                .toList());
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationError(e.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new FieldProblem(result.getMethodParameter().getParameterName(),
                                error.getDefaultMessage())))
                .toList());
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        // Solo los tipos incorrectos: con JSON mal formado, Jackson también puede dar la ruta de un campo.
        // Su mensaje no se expone, porque puede contener el valor.
        if (e.getCause() instanceof MismatchedInputException mismatch && !mismatch.getPath().isEmpty()) {
            return validationError(List.of(
                    new FieldProblem(mismatch.getPath().getFirst().getPropertyName(), INVALID_FORMAT)));
        }
        return validationError(List.of());
    }

    @Override
    protected ResponseEntity<Object> handleTypeMismatch(TypeMismatchException e,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return validationError(List.of(new FieldProblem(e.getPropertyName(), INVALID_FORMAT)));
    }

    private static ResponseEntity<Object> validationError(List<FieldProblem> errors) {
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, ApiErrors.VALIDATION_ERROR, "La petición no es válida");
        if (!errors.isEmpty()) {
            problem.setProperty("errors", errors);
        }
        return ResponseEntity.badRequest().body(problem);
    }

    private static ProblemDetail problem(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }
}
