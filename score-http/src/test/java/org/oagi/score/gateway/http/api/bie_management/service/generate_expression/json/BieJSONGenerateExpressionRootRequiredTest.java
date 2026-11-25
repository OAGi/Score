package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.json;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * The root "required" list is dropped only when a file holds several selected BIEs, not when one BIE is
 * wrapped with a Meta Header or a Pagination Response.
 */
class BieJSONGenerateExpressionRootRequiredTest {

    @Test
    void keepsTheWrappersAndTheBieOfASingleBieRequired() throws Exception {
        assertEquals(List.of("metaHeader", "paginationResponse", "preference"),
                writtenRequired(1, "metaHeader", "paginationResponse", "preference"));
    }

    @Test
    void namesARequiredPropertyOnce() throws Exception {
        assertEquals(List.of("metaHeader"), writtenRequired(1, "metaHeader", "metaHeader"));
    }

    @Test
    void requiresNoneOfSeveralSelectedBies() throws Exception {
        assertNull(writtenRequired(2, "preference", "attachment"));
    }

    private Object writtenRequired(int targetBieCount, String... required) throws Exception {
        BieJSONGenerateExpression expression = new BieJSONGenerateExpression(Json202012Dialect.INSTANCE);
        expression.afterPropertiesSet();
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("required", new ArrayList<>(List.of(required)));
        ReflectionTestUtils.setField(expression, "root", root);
        ReflectionTestUtils.setField(expression, "targetBieCount", targetBieCount);

        File file = expression.asFile("root-required-test");
        try {
            return JsonMapper.builder().build().readValue(Files.readString(file.toPath()), Map.class)
                    .get("required");
        } finally {
            file.delete();
        }
    }
}
