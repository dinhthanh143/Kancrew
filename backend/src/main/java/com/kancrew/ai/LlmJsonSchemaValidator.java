package com.kancrew.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class LlmJsonSchemaValidator {

    private final ObjectMapper objectMapper;

    public LlmJsonSchemaValidator(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public static class LlmSchemaValidationException extends RuntimeException {
        private final String errorCode;
        private final List<String> violations;

        public LlmSchemaValidationException(String errorCode, String message, List<String> violations) {
            super(message);
            this.errorCode = errorCode;
            this.violations = violations != null ? violations : List.of();
        }

        public String getErrorCode() {
            return errorCode;
        }

        public List<String> getViolations() {
            return violations;
        }
    }

    public <T> T validateAndParse(String rawJson, LlmJsonSchema schema, Class<T> targetType) {
        if (rawJson == null || rawJson.isBlank()) {
            throw new LlmSchemaValidationException(
                    "LLM_EMPTY_JSON",
                    "LLM returned empty response instead of JSON",
                    List.of("Response body was empty")
            );
        }

        String normalized = stripMarkdownFences(rawJson.trim());
        JsonNode root;
        try {
            root = objectMapper.readTree(normalized);
        } catch (JsonProcessingException ex) {
            throw new LlmSchemaValidationException(
                    "LLM_MALFORMED_JSON",
                    "LLM output is not valid JSON: " + ex.getOriginalMessage(),
                    List.of("Malformed JSON syntax: " + ex.getOriginalMessage())
            );
        }

        if (schema != null && schema.definition() != null && !schema.definition().isEmpty()) {
            List<String> violations = new ArrayList<>();
            validateNode("$", root, schema.definition(), violations);
            if (!violations.isEmpty()) {
                throw new LlmSchemaValidationException(
                        "LLM_SCHEMA_VIOLATION",
                        "LLM JSON failed schema validation: " + String.join("; ", violations),
                        violations
                );
            }
        }

        try {
            return objectMapper.treeToValue(root, targetType);
        } catch (JsonProcessingException ex) {
            throw new LlmSchemaValidationException(
                    "LLM_DESERIALIZATION_ERROR",
                    "JSON does not deserialize into " + targetType.getSimpleName() + ": " + ex.getOriginalMessage(),
                    List.of(ex.getOriginalMessage())
            );
        }
    }

    @SuppressWarnings("unchecked")
    private void validateNode(String path, JsonNode node, Map<String, Object> schema, List<String> violations) {
        if (node == null || node.isNull()) {
            Object nullable = schema.get("nullable");
            if (!Boolean.TRUE.equals(nullable)) {
                violations.add(path + " must not be null");
            }
            return;
        }

        String expectedType = schema.get("type") instanceof String s ? s.toLowerCase(Locale.ROOT) : null;
        if (expectedType != null && !matchesType(node, expectedType)) {
            violations.add(path + " must have type '" + expectedType + "'");
            return;
        }

        if ("object".equals(expectedType)) {
            validateObject(path, node, schema, violations);
        } else if ("array".equals(expectedType)) {
            validateArray(path, node, schema, violations);
        } else if ("string".equals(expectedType)) {
            validateString(path, node.asText(), schema, violations);
        } else if ("number".equals(expectedType) || "integer".equals(expectedType)) {
            validateNumber(path, node.asDouble(), schema, violations);
        }

        Object enumObj = schema.get("enum");
        if (enumObj instanceof Collection<?> allowed && !allowed.isEmpty()) {
            String textVal = node.isTextual() ? node.asText() : node.toString();
            boolean matched = allowed.stream().anyMatch(v -> String.valueOf(v).equals(textVal));
            if (!matched) {
                violations.add(path + " value '" + textVal + "' is not in allowed enum " + allowed);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void validateObject(String path, JsonNode node, Map<String, Object> schema, List<String> violations) {
        Object reqObj = schema.get("required");
        if (reqObj instanceof Collection<?> requiredFields) {
            for (Object req : requiredFields) {
                String fieldName = String.valueOf(req);
                if (!node.has(fieldName) || node.get(fieldName).isNull()) {
                    violations.add(path + "." + fieldName + " is required");
                }
            }
        }
        Object propsObj = schema.get("properties");
        if (propsObj instanceof Map<?, ?> propsMap) {
            for (Map.Entry<?, ?> entry : propsMap.entrySet()) {
                String fieldName = String.valueOf(entry.getKey());
                if (node.has(fieldName) && entry.getValue() instanceof Map<?, ?> childSchema) {
                    validateNode(path + "." + fieldName, node.get(fieldName), (Map<String, Object>) childSchema, violations);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void validateArray(String path, JsonNode node, Map<String, Object> schema, List<String> violations) {
        int size = node.size();
        if (schema.get("minItems") instanceof Number min && size < min.intValue()) {
            violations.add(path + " must have at least " + min.intValue() + " items");
        }
        if (schema.get("maxItems") instanceof Number max && size > max.intValue()) {
            violations.add(path + " must have at most " + max.intValue() + " items");
        }
        if (schema.get("items") instanceof Map<?, ?> itemSchema) {
            for (int i = 0; i < size; i++) {
                validateNode(path + "[" + i + "]", node.get(i), (Map<String, Object>) itemSchema, violations);
            }
        }
    }

    private void validateString(String path, String value, Map<String, Object> schema, List<String> violations) {
        if (schema.get("minLength") instanceof Number min && value.length() < min.intValue()) {
            violations.add(path + " length must be >= " + min.intValue());
        }
        if (schema.get("maxLength") instanceof Number max && value.length() > max.intValue()) {
            violations.add(path + " length must be <= " + max.intValue());
        }
    }

    private void validateNumber(String path, double value, Map<String, Object> schema, List<String> violations) {
        if (schema.get("minimum") instanceof Number min && value < min.doubleValue()) {
            violations.add(path + " must be >= " + min.doubleValue());
        }
        if (schema.get("maximum") instanceof Number max && value > max.doubleValue()) {
            violations.add(path + " must be <= " + max.doubleValue());
        }
    }

    private boolean matchesType(JsonNode node, String expectedType) {
        return switch (expectedType) {
            case "object" -> node.isObject();
            case "array" -> node.isArray();
            case "string" -> node.isTextual();
            case "integer" -> node.isIntegralNumber();
            case "number" -> node.isNumber();
            case "boolean" -> node.isBoolean();
            default -> true;
        };
    }

    private String stripMarkdownFences(String text) {
        if (!text.startsWith("```")) {
            return text;
        }
        int firstNewline = text.indexOf('\n');
        int lastFence = text.lastIndexOf("```");
        if (firstNewline > 0 && lastFence > firstNewline) {
            return text.substring(firstNewline + 1, lastFence).trim();
        }
        return text;
    }
}
