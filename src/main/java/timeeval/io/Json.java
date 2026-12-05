package timeeval.io;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.core.StreamReadFeature;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidDefinitionException;
import com.fasterxml.jackson.databind.exc.ValueInstantiationException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.type.LogicalType;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.format.DateTimeParseException;
import java.util.List;
import timeeval.ValidationException;
import timeeval.domain.EvaluationInput;
import timeeval.rules.RuleSet;

/**
 * Reads rule configurations and evaluation input from JSON.
 * Values must use their JSON types: no numbers or booleans as strings and vice versa.
 */
public final class Json {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .addModule(new SimpleModule().addDeserializer(Duration.class, new IsoDurationDeserializer()))
            .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(DeserializationFeature.FAIL_ON_NUMBERS_FOR_ENUMS)
            .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)
            .withCoercionConfigDefaults(config -> config
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
            .withCoercionConfig(LogicalType.Boolean, config -> config
                    .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail))
            .build();

    private Json() {
    }

    public static RuleSet readRules(Path file) throws IOException {
        return parseRules(Files.readString(file));
    }

    public static EvaluationInput readInput(Path file) throws IOException {
        return parseInput(Files.readString(file));
    }

    public static RuleSet parseRules(String json) {
        return parse(json, RuleSet.class);
    }

    public static EvaluationInput parseInput(String json) {
        return parse(json, EvaluationInput.class);
    }

    private static <T> T parse(String json, Class<T> type) {
        T value;
        try {
            value = MAPPER.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw translate(e);
        }
        if (value == null) {
            throw new ValidationException("document must contain a JSON object");
        }
        return value;
    }

    /**
     * Converts a Jackson error into a validation error naming its location in the document.
     * Mapping definition problems and unexpected constructor failures are internal errors.
     */
    static RuntimeException translate(JsonProcessingException e) {
        String path = e instanceof JsonMappingException mapping ? describe(mapping.getPath()) : "";
        ValidationException validation = validationCause(e);
        if (validation != null) {
            return invalid(path, validation.getMessage());
        }
        if (e instanceof InvalidDefinitionException || e instanceof ValueInstantiationException) {
            return new IllegalStateException("cannot map JSON"
                    + (path.isEmpty() ? "" : " at " + path) + ": " + e.getOriginalMessage(), e);
        }
        return invalid(path, e.getOriginalMessage());
    }

    private static ValidationException validationCause(Throwable e) {
        for (Throwable cause = e.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ValidationException validation) {
                return validation;
            }
        }
        return null;
    }

    private static ValidationException invalid(String path, String message) {
        return new ValidationException(path.isEmpty() ? message : path + ": " + message);
    }

    private static String describe(List<JsonMappingException.Reference> path) {
        StringBuilder text = new StringBuilder();
        for (JsonMappingException.Reference reference : path) {
            if (reference.getFieldName() != null) {
                text.append(text.length() == 0 ? "" : ".").append(reference.getFieldName());
            } else {
                text.append('[').append(reference.getIndex()).append(']');
            }
        }
        return text.toString();
    }

    /** Accepts only ISO-8601 duration strings; numbers would otherwise be read as seconds. */
    private static final class IsoDurationDeserializer extends StdScalarDeserializer<Duration> {

        IsoDurationDeserializer() {
            super(Duration.class);
        }

        @Override
        public Duration deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return (Duration) context.handleUnexpectedToken(Duration.class, parser);
            }
            try {
                return Duration.parse(parser.getText());
            } catch (DateTimeParseException e) {
                return (Duration) context.handleWeirdStringValue(Duration.class, parser.getText(),
                        "expected an ISO-8601 duration such as PT8H");
            }
        }
    }
}
