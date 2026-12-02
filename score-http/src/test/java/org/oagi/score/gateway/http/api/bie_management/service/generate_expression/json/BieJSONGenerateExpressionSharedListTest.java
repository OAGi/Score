package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.json;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * Associations that reuse the same BIE as an array share its {@code <name>List} schema only when their arrays are identical.
 */
class BieJSONGenerateExpressionSharedListTest {

    private final BieJSONGenerateExpression expression = new BieJSONGenerateExpression(Json202012Dialect.INSTANCE);
    private final Map<String, Object> definitions = new LinkedHashMap<>();

    @Test
    void sharesTheListSchemaOnlyWithAnIdenticalArray() {
        Map<String, Object> first = array(Map.of("$ref", "#/$defs/Reused"));
        Map<String, Object> shared = makeGlobal(first);
        assertEquals(1, shared.size());

        Map<String, Object> different = array(Map.of("anyOf", "null or the reference"));
        assertSame(different, makeGlobal(different));

        assertEquals(shared, makeGlobal(array(Map.of("$ref", "#/$defs/Reused"))));
        assertSame(first, definitions.get("ReusedList"));
    }

    private static Map<String, Object> array(Map<String, Object> items) {
        Map<String, Object> array = new LinkedHashMap<>();
        array.put("type", "array");
        array.put("items", items);
        return array;
    }

    private Map<String, Object> makeGlobal(Map<String, Object> array) {
        return ReflectionTestUtils.invokeMethod(expression, "makeGlobalPropertyIfArray", definitions, "Reused", array);
    }
}
