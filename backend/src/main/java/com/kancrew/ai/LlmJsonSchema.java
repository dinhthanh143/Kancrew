package com.kancrew.ai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record LlmJsonSchema(Map<String, Object> definition) {

    public static Map<String, Object> object(Map<String, Object> properties, List<String> required) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (required != null && !required.isEmpty()) {
            schema.put("required", required);
        }
        return schema;
    }

    public static Map<String, Object> array(Map<String, Object> items, Integer minItems, Integer maxItems) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "array");
        schema.put("items", items);
        if (minItems != null) {
            schema.put("minItems", minItems);
        }
        if (maxItems != null) {
            schema.put("maxItems", maxItems);
        }
        return schema;
    }

    public static Map<String, Object> string(Integer minLength, Integer maxLength) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "string");
        if (minLength != null) {
            schema.put("minLength", minLength);
        }
        if (maxLength != null) {
            schema.put("maxLength", maxLength);
        }
        return schema;
    }

    public static Map<String, Object> enumString(List<String> values) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "string");
        schema.put("enum", values);
        return schema;
    }

    public static Map<String, Object> number(Double minimum, Double maximum) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "number");
        if (minimum != null) {
            schema.put("minimum", minimum);
        }
        if (maximum != null) {
            schema.put("maximum", maximum);
        }
        return schema;
    }

    public static Map<String, Object> integer(Integer minimum, Integer maximum) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "integer");
        if (minimum != null) {
            schema.put("minimum", minimum);
        }
        if (maximum != null) {
            schema.put("maximum", maximum);
        }
        return schema;
    }

    public static Map<String, Object> bool() {
        return Map.of("type", "boolean");
    }
}
