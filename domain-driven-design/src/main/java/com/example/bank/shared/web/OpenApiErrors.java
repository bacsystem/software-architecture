package com.example.bank.shared.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import java.util.List;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;

/** Documenta en OpenAPI los errores declarados con ApiErrors, agrupados por estado HTTP. */
@Component
class OpenApiErrors implements OperationCustomizer, OpenApiCustomizer {

    private static final String PROBLEM = "Problem";

    @Override
    public Operation customize(Operation operation, HandlerMethod method) {
        ApiErrors errors = method.getMethodAnnotation(ApiErrors.class);
        if (errors != null) {
            document(operation, HttpStatus.BAD_REQUEST, ApiErrors.VALIDATION_ERROR);
            document(operation, HttpStatus.NOT_FOUND, errors.notFound());
            document(operation, HttpStatus.UNPROCESSABLE_CONTENT, errors.rules());
            if (errors.locks()) {
                document(operation, HttpStatus.SERVICE_UNAVAILABLE, ApiErrors.TEMPORARILY_UNAVAILABLE);
            }
        }
        return operation;
    }

    @Override
    public void customise(OpenAPI api) {
        if (api.getComponents() == null) {
            api.setComponents(new Components());
        }
        api.getComponents().addSchemas(PROBLEM, problemSchema());
    }

    private static void document(Operation operation, HttpStatus status, String... codes) {
        if (codes.length > 0) {
            operation.getResponses().addApiResponse(String.valueOf(status.value()), response(List.of(codes)));
        }
    }

    private static ApiResponse response(List<String> codes) {
        Schema<?> code = new ObjectSchema().addProperty("code", new StringSchema()._enum(codes));
        Schema<?> schema = new Schema<>().addAllOfItem(new Schema<>().$ref(PROBLEM)).addAllOfItem(code);
        return new ApiResponse()
                .description(String.join(", ", codes))
                .content(new Content().addMediaType(
                        org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                        new MediaType().schema(schema)));
    }

    private static Schema<?> problemSchema() {
        Schema<?> fieldProblem = new ObjectSchema()
                .addProperty("field", new StringSchema())
                .addProperty("message", new StringSchema());
        return new ObjectSchema()
                .addProperty("title", new StringSchema())
                .addProperty("status", new IntegerSchema())
                .addProperty("detail", new StringSchema())
                .addProperty("code", new StringSchema().description("Código estable del error"))
                .addProperty("errors", new ArraySchema().items(fieldProblem)
                        .description("Campos no válidos; solo en algunos VALIDATION_ERROR"));
    }
}
