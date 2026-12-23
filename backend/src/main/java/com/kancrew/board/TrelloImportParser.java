package com.kancrew.board;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.board.FormulaInjectionSanitizer.SanitizedValue;
import com.kancrew.board.dto.ImportPreviewColumn;
import com.kancrew.board.dto.ImportPreviewRow;
import com.kancrew.board.dto.ImportSubtaskItem;
import com.kancrew.common.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class TrelloImportParser {

    public static final int MAX_IMPORT_ROWS = 500;
    private static final int MAX_TITLE_LEN = 255;
    private static final int MAX_COLUMN_NAME_LEN = 80;

    private final ObjectMapper objectMapper;
    private final FormulaInjectionSanitizer sanitizer;

    public TrelloImportParser(ObjectMapper objectMapper, FormulaInjectionSanitizer sanitizer) {
        this.objectMapper = objectMapper;
        this.sanitizer = sanitizer;
    }

    public record ParsedTrelloBoard(
            List<ImportPreviewColumn> columns,
            List<ImportPreviewRow> rows,
            int skippedArchivedCount
    ) {
    }

    public ParsedTrelloBoard parse(byte[] jsonBytes, Set<String> existingColumnNamesLower) {
        JsonNode root;
        try {
            String raw = new String(jsonBytes, StandardCharsets.UTF_8);
            if (!raw.isEmpty() && raw.charAt(0) == '\uFEFF') {
                raw = raw.substring(1);
            }
            root = objectMapper.readTree(raw);
        } catch (IOException ex) {
            throw new BadRequestException("INVALID_TRELLO_JSON", "Malformed JSON in Trello export file");
        }

        if (root == null || !root.isObject() || (!root.has("cards") && !root.has("lists"))) {
            throw new BadRequestException(
                    "INVALID_TRELLO_JSON",
                    "Trello JSON must be an object containing 'lists' and 'cards' arrays"
            );
        }

        Map<String, String> listIdToName = new LinkedHashMap<>();
        Map<String, Integer> columnTaskCounts = new LinkedHashMap<>();

        List<JsonNode> listNodes = sortedNodes(root.path("lists"));
        for (JsonNode listNode : listNodes) {
            if (listNode.path("closed").asBoolean(false)) {
                continue;
            }
            String listId = listNode.path("id").asText("").trim();
            String rawName = listNode.path("name").asText("").trim();
            if (!listId.isEmpty() && !rawName.isEmpty()) {
                SanitizedValue cleanCol = sanitizer.sanitize(rawName);
                String colName = truncate(cleanCol.value().isEmpty() ? "Untitled" : cleanCol.value(), MAX_COLUMN_NAME_LEN);
                listIdToName.put(listId, colName);
                columnTaskCounts.putIfAbsent(colName, 0);
            }
        }

        Map<String, List<ImportSubtaskItem>> checklistById = new HashMap<>();
        Map<String, List<ImportSubtaskItem>> checklistsByCardId = new HashMap<>();
        JsonNode checklistsNode = root.path("checklists");
        if (checklistsNode.isArray()) {
            for (JsonNode clNode : checklistsNode) {
                List<ImportSubtaskItem> items = parseCheckItems(clNode.path("checkItems"));
                String clId = clNode.path("id").asText("").trim();
                String cardId = clNode.path("idCard").asText("").trim();
                if (!clId.isEmpty()) {
                    checklistById.put(clId, items);
                }
                if (!cardId.isEmpty() && !items.isEmpty()) {
                    checklistsByCardId.computeIfAbsent(cardId, k -> new ArrayList<>()).addAll(items);
                }
            }
        }

        List<JsonNode> cardNodes = sortedNodes(root.path("cards"));
        List<ImportPreviewRow> rows = new ArrayList<>();
        int skippedArchivedCount = 0;
        int rowNumber = 0;

        for (JsonNode cardNode : cardNodes) {
            if (cardNode.path("closed").asBoolean(false)) {
                skippedArchivedCount++;
                continue;
            }
            if (rows.size() >= MAX_IMPORT_ROWS) {
                break;
            }
            rowNumber++;

            List<String> warnings = new ArrayList<>();
            boolean formulaSanitized = false;

            SanitizedValue titleSanitized = sanitizer.sanitize(cardNode.path("name").asText(""));
            if (titleSanitized.neutralized()) {
                formulaSanitized = true;
                warnings.add("Phát hiện ký tự công thức ở tiêu đề và đã được vô hiệu hóa");
            }
            String title = titleSanitized.value() != null ? titleSanitized.value() : "";
            boolean valid = !title.isBlank();
            if (!valid) {
                warnings.add("Thiếu tiêu đề card (bắt buộc)");
            } else if (title.length() > MAX_TITLE_LEN) {
                title = title.substring(0, MAX_TITLE_LEN);
                warnings.add("Tiêu đề vượt quá 255 ký tự và đã được cắt ngắn");
            }

            String idList = cardNode.path("idList").asText("").trim();
            String columnName = listIdToName.get(idList);
            if (columnName == null || columnName.isBlank()) {
                columnName = "Backlog";
                warnings.add("Không tìm thấy list gốc trong Trello JSON, mặc định vào cột 'Backlog'");
            }
            columnTaskCounts.merge(columnName, 1, Integer::sum);

            SanitizedValue descSanitized = sanitizer.sanitize(cardNode.path("desc").asText(null));
            if (descSanitized.neutralized()) {
                formulaSanitized = true;
                warnings.add("Phát hiện ký tự công thức ở mô tả và đã được vô hiệu hóa");
            }
            String description = (descSanitized.value() == null || descSanitized.value().isBlank())
                    ? null
                    : descSanitized.value();

            Instant dueDate = null;
            String rawDue = cardNode.path("due").isNull() ? null : cardNode.path("due").asText(null);
            if (rawDue != null && !rawDue.isBlank()) {
                dueDate = parseTrelloDue(rawDue.trim());
                if (dueDate == null) {
                    warnings.add("Không thể đọc định dạng due date: '" + rawDue + "'");
                }
            }

            TaskPriority priority = inferPriorityFromLabels(cardNode.path("labels"));
            List<ImportSubtaskItem> subtasks = resolveCardSubtasks(cardNode, checklistById, checklistsByCardId);

            rows.add(new ImportPreviewRow(
                    rowNumber,
                    title,
                    columnName,
                    description,
                    priority,
                    dueDate,
                    null,
                    null,
                    subtasks,
                    valid,
                    formulaSanitized,
                    warnings
            ));
        }

        List<ImportPreviewColumn> columns = columnTaskCounts.entrySet().stream()
                .map(entry -> new ImportPreviewColumn(
                        entry.getKey(),
                        existingColumnNamesLower.contains(entry.getKey().toLowerCase(Locale.ROOT)),
                        isLikelyDoneColumn(entry.getKey()),
                        entry.getValue()
                ))
                .toList();

        return new ParsedTrelloBoard(columns, rows, skippedArchivedCount);
    }

    private List<JsonNode> sortedNodes(JsonNode arrayNode) {
        if (!arrayNode.isArray()) {
            return List.of();
        }
        List<JsonNode> list = new ArrayList<>();
        arrayNode.forEach(list::add);
        list.sort(Comparator.comparingDouble(n -> n.path("pos").asDouble(0.0)));
        return list;
    }

    private List<ImportSubtaskItem> parseCheckItems(JsonNode checkItemsNode) {
        List<JsonNode> sorted = sortedNodes(checkItemsNode);
        List<ImportSubtaskItem> items = new ArrayList<>();
        for (JsonNode itemNode : sorted) {
            SanitizedValue clean = sanitizer.sanitize(itemNode.path("name").asText(""));
            if (clean.value() != null && !clean.value().isBlank()) {
                boolean completed = "complete".equalsIgnoreCase(itemNode.path("state").asText(""));
                items.add(new ImportSubtaskItem(truncate(clean.value(), MAX_TITLE_LEN), completed));
            }
        }
        return items;
    }

    private List<ImportSubtaskItem> resolveCardSubtasks(
            JsonNode cardNode,
            Map<String, List<ImportSubtaskItem>> checklistById,
            Map<String, List<ImportSubtaskItem>> checklistsByCardId
    ) {
        List<ImportSubtaskItem> combined = new ArrayList<>();
        JsonNode idChecklists = cardNode.path("idChecklists");
        if (idChecklists.isArray() && !idChecklists.isEmpty()) {
            for (JsonNode idNode : idChecklists) {
                List<ImportSubtaskItem> found = checklistById.get(idNode.asText(""));
                if (found != null) {
                    combined.addAll(found);
                }
            }
        } else {
            String cardId = cardNode.path("id").asText("");
            List<ImportSubtaskItem> found = checklistsByCardId.get(cardId);
            if (found != null) {
                combined.addAll(found);
            }
        }
        return combined.size() > 50 ? combined.subList(0, 50) : combined;
    }

    private TaskPriority inferPriorityFromLabels(JsonNode labelsNode) {
        if (!labelsNode.isArray()) {
            return TaskPriority.MEDIUM;
        }
        for (JsonNode label : labelsNode) {
            String name = label.path("name").asText("").trim().toLowerCase(Locale.ROOT);
            String color = label.path("color").asText("").trim().toLowerCase(Locale.ROOT);
            if (name.contains("urgent") || name.contains("critical") || name.contains("p0") || "red".equals(color)) {
                return TaskPriority.URGENT;
            }
            if (name.contains("high") || name.contains("p1") || "orange".equals(color)) {
                return TaskPriority.HIGH;
            }
            if (name.contains("low") || name.contains("p3") || "green".equals(color)) {
                return TaskPriority.LOW;
            }
        }
        return TaskPriority.MEDIUM;
    }

    private Instant parseTrelloDue(String raw) {
        try {
            return Instant.parse(raw);
        } catch (Exception ignored) {
            try {
                return LocalDate.parse(raw).atStartOfDay(ZoneOffset.UTC).toInstant();
            } catch (Exception ignored2) {
                return null;
            }
        }
    }

    private static boolean isLikelyDoneColumn(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.equals("done") || lower.contains("completed") || lower.contains("hoàn thành") || lower.contains("hoàn tất");
    }

    private static String truncate(String value, int maxLen) {
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
