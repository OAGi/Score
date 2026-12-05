package org.oagi.score.gateway.http.api.bie_management.service.generate_expression;

import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * BIE values are stored as text, but a schema must state them in the type of the value they constrain.
 */
public final class PrimitiveValues {

    private PrimitiveValues() {
    }

    /**
     * @return the value in the JSON type named by {@code type}; the value itself when the type is not
     * {@code boolean}, {@code integer} or {@code number}, or when the text cannot be read as that type
     */
    public static Object toJsonType(Object value, Object type) {
        if (!(value instanceof String text) || !StringUtils.hasLength(text.trim())) {
            return value;
        }

        String trimmed = text.trim();
        if ("boolean".equals(type)) {
            if ("true".equalsIgnoreCase(trimmed)) {
                return true;
            }
            if ("false".equalsIgnoreCase(trimmed)) {
                return false;
            }
            return value;
        }

        try {
            if ("integer".equals(type)) {
                return new BigInteger(trimmed);
            }
            if ("number".equals(type)) {
                return new BigDecimal(trimmed);
            }
        } catch (NumberFormatException ignored) {
            return value;
        }

        return value;
    }

    /**
     * Converts the {@code const}, {@code enum} and {@code default} values of {@code schema} to {@code type}.
     */
    public static void adaptValueConstraint(Map<String, Object> schema, Object type) {
        for (String key : List.of("const", "default")) {
            if (schema.containsKey(key)) {
                schema.put(key, toJsonType(schema.get(key), type));
            }
        }
        if (schema.get("enum") instanceof List<?> values) {
            schema.put("enum", values.stream()
                    .map(value -> toJsonType(value, type))
                    .collect(Collectors.toList()));
        }
    }

    /**
     * Converts the {@code example} and {@code examples} values of {@code schema} to {@code type}.
     */
    public static void adaptExample(Map<String, Object> schema, Object type) {
        if (schema.containsKey("example")) {
            schema.put("example", toJsonType(schema.get("example"), type));
        }
        if (schema.get("examples") instanceof List<?> examples) {
            schema.put("examples", examples.stream()
                    .map(example -> toJsonType(example, type))
                    .collect(Collectors.toList()));
        }
    }
}
