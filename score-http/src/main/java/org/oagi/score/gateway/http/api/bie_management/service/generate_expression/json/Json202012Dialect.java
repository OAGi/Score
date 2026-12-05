package org.oagi.score.gateway.http.api.bie_management.service.generate_expression.json;

import org.oagi.score.gateway.http.api.bie_management.service.generate_expression.PrimitiveValues;
import org.oagi.score.gateway.http.api.xbt_management.model.XbtSummaryRecord;

import java.util.*;
import java.util.stream.Collectors;

/** JSON Schema 2020-12. */
public class Json202012Dialect implements BieJsonSchemaDialect {

    public static final Json202012Dialect INSTANCE = new Json202012Dialect();

    @Override
    public String schemaUri() {
        return "https://json-schema.org/draft/2020-12/schema";
    }

    @Override
    public String definitionsKeyword() {
        return "$defs";
    }

    @Override
    public String idKeyword() {
        return "$id";
    }

    @Override
    public boolean supportsSeparateSchemaFiles() {
        return true;
    }

    @Override
    public String xbtJsonSchemaMap(XbtSummaryRecord xbt) {
        return xbt.jbt202012Map();
    }

    @Override
    public Map<String, Object> nullable(Map<String, Object> schema, boolean isNillable) {
        if (isNillable) {
            Object type = schema.get("type");
            if (type instanceof String) {
                if (!"null".equals(type)) {
                    schema.put("type", Arrays.asList(type, "null"));
                }
                return schema;
            }
            if (type instanceof Collection) {
                List<Object> typeList = new ArrayList<>((Collection) type);
                if (!typeList.contains("null")) {
                    typeList.add("null");
                }
                schema.put("type", typeList);
                return schema;
            }

            // Fallback for schemas without explicit 'type' (e.g. $ref with siblings).
            Map<String, Object> prop = new LinkedHashMap<>();
            prop.put("anyOf", Arrays.asList(schema, Map.of("type", "null")));
            return prop;
        }

        return schema;
    }

    @Override
    public void fixedValue(Map<String, Object> schema, String fixedValue) {
        schema.put("const", fixedValue);
    }

    @Override
    public Map<String, Object> withReference(Map<String, Object> schema, String ref) {
        LinkedHashMap<String, Object> ordered = new LinkedHashMap<>();
        ordered.put("$ref", ref);
        for (Map.Entry<String, Object> entry : schema.entrySet()) {
            if ("$ref".equals(entry.getKey())) {
                continue;
            }
            ordered.put(entry.getKey(), entry.getValue());
        }
        return ordered;
    }

    @Override
    public void adaptToReference(Map<String, Object> schema, String ref, Map<String, Object> definitions) {
        if (schema == null) {
            return;
        }

        Object type = referencedType(ref, definitions);
        PrimitiveValues.adaptValueConstraint(schema, type);

        if (schema.get("examples") instanceof List<?> examples) {
            schema.put("examples", examples.stream()
                    .map(example -> PrimitiveValues.toJsonType(example, type))
                    .collect(Collectors.toList()));
        }
    }

    @Override
    public List<String> scContentCopyKeys() {
        return Arrays.asList("const", "default", "examples");
    }
}
