package com.example.bankaccount.web;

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
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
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
            Map<HttpStatus, List<String>> codesByStatus = Stream.of(errors.value()).collect(
                    Collectors.groupingBy(ErrorCode::status, TreeMap::new,
                            Collectors.mapping(ErrorCode::name, Collectors.toList())));
            codesByStatus.forEach((status, codes) -> operation.getResponses()
                    .addApiResponse(String.valueOf(status.value()), response(codes)));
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
