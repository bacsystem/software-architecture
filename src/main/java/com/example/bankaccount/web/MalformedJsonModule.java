package com.example.bankaccount.web;

import org.springframework.stereotype.Component;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.core.exc.StreamReadException;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.deser.DeserializationProblemHandler;
import tools.jackson.databind.module.SimpleModule;

/**
 * Distingue el JSON mal formado de un campo con un tipo incorrecto. Jackson se detiene en el primer tipo
 * incorrecto sin leer el resto; aquí se lee hasta el final y, si está mal formado, ese es el error que se lanza.
 */
@Component
class MalformedJsonModule extends SimpleModule {

    @Override
    public void setupModule(SetupContext context) {
        super.setupModule(context);
        context.addHandler(new ReadToTheEnd());
    }

    private static class ReadToTheEnd extends DeserializationProblemHandler {

        @Override
        public Object handleUnexpectedToken(DeserializationContext context, JavaType targetType, JsonToken token,
                JsonParser parser, String failureMessage) {
            return readToTheEnd(parser);
        }

        @Override
        public Object handleWeirdStringValue(DeserializationContext context, Class<?> targetType, String value,
                String failureMessage) {
            return readToTheEnd(context.getParser());
        }

        @Override
        public Object handleWeirdNumberValue(DeserializationContext context, Class<?> targetType, Number value,
                String failureMessage) {
            return readToTheEnd(context.getParser());
        }

        private static Object readToTheEnd(JsonParser parser) {
            // nextToken() lanza StreamReadException si el JSON está mal formado, pero acepta varios valores seguidos.
            boolean complete = parser.streamReadContext().inRoot();
            while (parser.nextToken() != null) {
                if (complete) {
                    throw new StreamReadException(parser, "Contenido después del final del JSON");
                }
                complete = parser.streamReadContext().inRoot();
            }
            return NOT_HANDLED;
        }
    }
}
