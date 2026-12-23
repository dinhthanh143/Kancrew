package com.kancrew.board;

import com.kancrew.board.FormulaInjectionSanitizer.SanitizedValue;
import com.kancrew.board.dto.ImportColumnMapping;
import com.kancrew.board.dto.ImportPreviewColumn;
import com.kancrew.board.dto.ImportPreviewRow;
import com.kancrew.board.dto.ImportSourceType;
import com.kancrew.common.exception.BadRequestException;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class ImportSpreadsheetParser {

    public static final int MAX_IMPORT_ROWS = 500;
    private static final int MAX_TITLE_LEN = 255;
    private static final int MAX_COLUMN_NAME_LEN = 80;
    private static final DateTimeFormatter DMY_SLASH = DateTimeFormatter.ofPattern("d/M/yyyy");
    private static final DateTimeFormatter DMY_DASH = DateTimeFormatter.ofPattern("d-M-yyyy");

    private final FormulaInjectionSanitizer sanitizer;

    public ImportSpreadsheetParser(FormulaInjectionSanitizer sanitizer) {
        this.sanitizer = sanitizer;
    }

    public record ParsedSpreadsheet(
            List<String> detectedHeaders,
            ImportColumnMapping appliedMapping,
            List<ImportPreviewColumn> columns,
            List<ImportPreviewRow> rows
    ) {
    }

    private record RawCell(String text, boolean formulaCell) {
    }

    public ParsedSpreadsheet parse(
            byte[] bytes,
            ImportSourceType sourceType,
            ImportColumnMapping requestedMapping,
            Set<String> existingColumnNamesLower,
            String defaultColumnName,
            Map<String, String> projectMemberLookup
    ) {
        List<List<RawCell>> table = switch (sourceType) {
            case CSV -> parseCsvTable(bytes);
            case XLSX -> parseXlsxTable(bytes);
            case TRELLO_JSON -> throw new BadRequestException("INVALID_SOURCE_TYPE", "JSON must use Trello parser");
        };

        if (table.isEmpty() || table.get(0).isEmpty()) {
            throw new BadRequestException("EMPTY_SPREADSHEET", "Spreadsheet file contains no header row");
        }

        List<String> headers = table.get(0).stream()
                .map(cell -> sanitizer.sanitize(cell.text()).value())
                .toList();

        ImportColumnMapping mapping = resolveMapping(headers, requestedMapping);
        Map<String, Integer> headerIndex = new LinkedHashMap<>();
        for (int i = 0; i < headers.size(); i++) {
            String key = headers.get(i);
            if (!key.isBlank()) {
                headerIndex.putIfAbsent(key.toLowerCase(Locale.ROOT), i);
            }
        }

        List<ImportPreviewRow> previewRows = new ArrayList<>();
        Map<String, Integer> columnCounts = new LinkedHashMap<>();
        String fallbackCol = (defaultColumnName != null && !defaultColumnName.isBlank()) ? defaultColumnName : "Backlog";

        for (int r = 1; r < table.size(); r++) {
            List<RawCell> rawRow = table.get(r);
            if (isRowEmpty(rawRow)) {
                continue;
            }
            if (previewRows.size() >= MAX_IMPORT_ROWS) {
                break;
            }

            int rowNumber = r + 1;
            List<String> warnings = new ArrayList<>();
            boolean formulaSanitized = false;

            CellRead titleRead = readMappedCell(rawRow, headerIndex, mapping.titleColumn());
            if (titleRead.formulaTriggered()) {
                formulaSanitized = true;
                warnings.add("Phát hiện ký tự công thức (Formula Injection) ở cột tiêu đề và đã vô hiệu hóa");
            }
            String title = titleRead.text() != null ? titleRead.text() : "";
            boolean valid = !title.isBlank();
            if (!valid) {
                warnings.add("Thiếu tiêu đề task (bắt buộc)");
            } else if (title.length() > MAX_TITLE_LEN) {
                title = title.substring(0, MAX_TITLE_LEN);
                warnings.add("Tiêu đề vượt quá 255 ký tự và đã được cắt ngắn");
            }

            CellRead colRead = readMappedCell(rawRow, headerIndex, mapping.columnColumn());
            if (colRead.formulaTriggered()) {
                formulaSanitized = true;
                warnings.add("Phát hiện ký tự công thức ở tên cột và đã vô hiệu hóa");
            }
            String columnName = colRead.text();
            if (columnName == null || columnName.isBlank()) {
                columnName = fallbackCol;
                warnings.add("Thiếu cột trạng thái, mặc định vào '" + fallbackCol + "'");
            } else if (columnName.length() > MAX_COLUMN_NAME_LEN) {
                columnName = columnName.substring(0, MAX_COLUMN_NAME_LEN);
                warnings.add("Tên cột vượt quá 80 ký tự và đã được cắt ngắn");
            }
            columnCounts.merge(columnName, 1, Integer::sum);

            CellRead descRead = readMappedCell(rawRow, headerIndex, mapping.descriptionColumn());
            if (descRead.formulaTriggered()) {
                formulaSanitized = true;
                warnings.add("Phát hiện ký tự công thức ở mô tả và đã vô hiệu hóa");
            }
            String description = (descRead.text() == null || descRead.text().isBlank()) ? null : descRead.text();

            CellRead prioRead = readMappedCell(rawRow, headerIndex, mapping.priorityColumn());
            if (prioRead.formulaTriggered()) {
                formulaSanitized = true;
                warnings.add("Phát hiện ký tự công thức ở độ ưu tiên và đã vô hiệu hóa");
            }
            TaskPriority priority = parsePriority(prioRead.text(), warnings);

            CellRead dueRead = readMappedCell(rawRow, headerIndex, mapping.dueDateColumn());
            Instant dueDate = parseDueDate(dueRead.text(), warnings);

            CellRead estRead = readMappedCell(rawRow, headerIndex, mapping.estimateHoursColumn());
            BigDecimal estimateHours = parseEstimateHours(estRead.text(), warnings);

            CellRead assigneeRead = readMappedCell(rawRow, headerIndex, mapping.assigneeColumn());
            if (assigneeRead.formulaTriggered()) {
                formulaSanitized = true;
                warnings.add("Phát hiện ký tự công thức ở assignee và đã vô hiệu hóa");
            }
            String assigneeUsername = resolveAssignee(assigneeRead.text(), projectMemberLookup, warnings);

            previewRows.add(new ImportPreviewRow(
                    rowNumber,
                    title,
                    columnName,
                    description,
                    priority,
                    dueDate,
                    estimateHours,
                    assigneeUsername,
                    List.of(),
                    valid,
                    formulaSanitized,
                    warnings
            ));
        }

        List<ImportPreviewColumn> columns = columnCounts.entrySet().stream()
                .map(entry -> new ImportPreviewColumn(
                        entry.getKey(),
                        existingColumnNamesLower.contains(entry.getKey().toLowerCase(Locale.ROOT)),
                        isLikelyDoneColumn(entry.getKey()),
                        entry.getValue()
                ))
                .toList();

        return new ParsedSpreadsheet(headers, mapping, columns, previewRows);
    }

    private List<List<RawCell>> parseCsvTable(byte[] bytes) {
        String content = new String(bytes, StandardCharsets.UTF_8);
        if (!content.isEmpty() && content.charAt(0) == '\uFEFF') {
            content = content.substring(1);
        }
        char delimiter = detectCsvDelimiter(content);
        List<List<RawCell>> rows = new ArrayList<>();
        List<RawCell> currentRow = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '"') {
                        field.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    field.append(c);
                }
            } else {
                if (c == '"') {
                    inQuotes = true;
                } else if (c == delimiter) {
                    currentRow.add(new RawCell(field.toString(), false));
                    field.setLength(0);
                } else if (c == '\r') {
                    if (i + 1 < content.length() && content.charAt(i + 1) == '\n') {
                        i++;
                    }
                    currentRow.add(new RawCell(field.toString(), false));
                    field.setLength(0);
                    rows.add(currentRow);
                    currentRow = new ArrayList<>();
                } else if (c == '\n') {
                    currentRow.add(new RawCell(field.toString(), false));
                    field.setLength(0);
                    rows.add(currentRow);
                    currentRow = new ArrayList<>();
                } else {
                    field.append(c);
                }
            }
        }
        if (field.length() > 0 || !currentRow.isEmpty()) {
            currentRow.add(new RawCell(field.toString(), false));
            rows.add(currentRow);
        }
        return rows;
    }

    private char detectCsvDelimiter(String content) {
        int newlineIdx = content.indexOf('\n');
        String firstLine = newlineIdx >= 0 ? content.substring(0, newlineIdx) : content;
        int commas = 0;
        int semicolons = 0;
        boolean inQuotes = false;
        for (int i = 0; i < firstLine.length(); i++) {
            char c = firstLine.charAt(i);
            if (c == '"') {
                inQuotes = !inQuotes;
            } else if (!inQuotes) {
                if (c == ',') commas++;
                else if (c == ';') semicolons++;
            }
        }
        return semicolons > commas ? ';' : ',';
    }

    private List<List<RawCell>> parseXlsxTable(byte[] bytes) {
        ZipSecureFile.setMinInflateRatio(0.01d);
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            if (workbook.getNumberOfSheets() == 0) {
                return List.of();
            }
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            int lastRowNum = Math.min(sheet.getLastRowNum(), MAX_IMPORT_ROWS + 50);
            List<List<RawCell>> table = new ArrayList<>();

            int maxCols = 0;
            Row headerRow = sheet.getRow(sheet.getFirstRowNum());
            if (headerRow != null) {
                maxCols = Math.max(0, headerRow.getLastCellNum());
            }

            for (int r = sheet.getFirstRowNum(); r <= lastRowNum; r++) {
                Row row = sheet.getRow(r);
                if (row == null) {
                    continue;
                }
                int colLimit = Math.max(maxCols, Math.max(0, (int) row.getLastCellNum()));
                List<RawCell> cells = new ArrayList<>(colLimit);
                for (int c = 0; c < colLimit; c++) {
                    Cell cell = row.getCell(c);
                    cells.add(extractXlsxCell(cell, formatter));
                }
                table.add(cells);
            }
            return table;
        } catch (IOException | RuntimeException ex) {
            throw new BadRequestException("INVALID_XLSX_FILE", "Could not parse .xlsx workbook");
        }
    }

    private RawCell extractXlsxCell(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return new RawCell("", false);
        }
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            String formulaText = "=" + cell.getCellFormula();
            CellType cached = cell.getCachedFormulaResultType();
            String display = switch (cached) {
                case STRING -> cell.getStringCellValue();
                case NUMERIC -> DateUtil.isCellDateFormatted(cell)
                        ? cell.getLocalDateTimeCellValue().toLocalDate().toString()
                        : formatter.formatCellValue(cell);
                case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
                default -> formulaText;
            };
            return new RawCell(display, true);
        }
        if (type == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return new RawCell(cell.getLocalDateTimeCellValue().toLocalDate().toString(), false);
        }
        return new RawCell(formatter.formatCellValue(cell), false);
    }

    private ImportColumnMapping resolveMapping(List<String> headers, ImportColumnMapping requested) {
        return new ImportColumnMapping(
                chooseColumn(headers, requested != null ? requested.titleColumn() : null,
                        List.of("title", "tên task", "ten task", "task", "tiêu đề", "tieu de", "name", "card name")),
                chooseColumn(headers, requested != null ? requested.columnColumn() : null,
                        List.of("column", "status", "cột", "cot", "trạng thái", "trang thai", "list", "stage")),
                chooseColumn(headers, requested != null ? requested.descriptionColumn() : null,
                        List.of("description", "mô tả", "mo ta", "desc", "details", "ghi chú")),
                chooseColumn(headers, requested != null ? requested.priorityColumn() : null,
                        List.of("priority", "độ ưu tiên", "do uu tien", "ưu tiên", "uu tien")),
                chooseColumn(headers, requested != null ? requested.dueDateColumn() : null,
                        List.of("due_date", "duedate", "due date", "due", "deadline", "hạn chót", "han chot")),
                chooseColumn(headers, requested != null ? requested.estimateHoursColumn() : null,
                        List.of("estimate_hours", "estimate", "hours", "giờ", "gio", "ước lượng")),
                chooseColumn(headers, requested != null ? requested.assigneeColumn() : null,
                        List.of("assignee", "assigned to", "người thực hiện", "nguoi thuc hien", "owner", "username"))
        );
    }

    private String chooseColumn(List<String> headers, String explicitName, List<String> aliases) {
        if (explicitName != null && !explicitName.isBlank()) {
            String targetLower = explicitName.trim().toLowerCase(Locale.ROOT);
            for (String h : headers) {
                if (h.toLowerCase(Locale.ROOT).equals(targetLower)) {
                    return h;
                }
            }
        }
        for (String alias : aliases) {
            for (String h : headers) {
                if (h.toLowerCase(Locale.ROOT).equals(alias)) {
                    return h;
                }
            }
        }
        return null;
    }

    private record CellRead(String text, boolean formulaTriggered) {
    }

    private CellRead readMappedCell(List<RawCell> row, Map<String, Integer> headerIndex, String mappedHeader) {
        if (mappedHeader == null || mappedHeader.isBlank()) {
            return new CellRead("", false);
        }
        Integer idx = headerIndex.get(mappedHeader.toLowerCase(Locale.ROOT));
        if (idx == null || idx < 0 || idx >= row.size()) {
            return new CellRead("", false);
        }
        RawCell cell = row.get(idx);
        SanitizedValue cleaned = sanitizer.sanitize(cell.text());
        return new CellRead(cleaned.value(), cell.formulaCell() || cleaned.neutralized());
    }

    private TaskPriority parsePriority(String raw, List<String> warnings) {
        if (raw == null || raw.isBlank()) {
            return TaskPriority.MEDIUM;
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        return switch (norm) {
            case "LOW", "THẤP", "THAP", "P3" -> TaskPriority.LOW;
            case "MEDIUM", "TRUNG BÌNH", "TRUNG BINH", "NORMAL", "P2" -> TaskPriority.MEDIUM;
            case "HIGH", "CAO", "P1" -> TaskPriority.HIGH;
            case "URGENT", "KHẨN CẤP", "KHAN CAP", "CRITICAL", "P0" -> TaskPriority.URGENT;
            default -> {
                warnings.add("Độ ưu tiên '" + raw + "' không hợp lệ, mặc định MEDIUM");
                yield TaskPriority.MEDIUM;
            }
        };
    }

    private Instant parseDueDate(String raw, List<String> warnings) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ignored) {
            // Try ISO date and common DMY formats
        }
        for (DateTimeFormatter fmt : List.of(DateTimeFormatter.ISO_LOCAL_DATE, DMY_SLASH, DMY_DASH)) {
            try {
                return LocalDate.parse(trimmed, fmt).atStartOfDay(ZoneOffset.UTC).toInstant();
            } catch (DateTimeParseException ignored) {
                // Continue trying supported formats
            }
        }
        warnings.add("Định dạng hạn chót '" + trimmed + "' không hợp lệ, bỏ qua");
        return null;
    }

    private BigDecimal parseEstimateHours(String raw, List<String> warnings) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            BigDecimal val = new BigDecimal(raw.trim().replace(',', '.'));
            if (val.compareTo(BigDecimal.ZERO) < 0 || val.compareTo(new BigDecimal("999.99")) > 0) {
                warnings.add("Estimate hours phải nằm trong 0..999.99, bỏ qua");
                return null;
            }
            return val;
        } catch (NumberFormatException ex) {
            warnings.add("Estimate hours '" + raw + "' không phải số hợp lệ");
            return null;
        }
    }

    private String resolveAssignee(String raw, Map<String, String> projectMemberLookup, List<String> warnings) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String key = raw.trim().replaceFirst("^@+", "").toLowerCase(Locale.ROOT);
        String matched = projectMemberLookup.get(key);
        if (matched == null) {
            warnings.add("Không tìm thấy thành viên '" + raw.trim() + "' trong dự án, bỏ qua assignee");
            return null;
        }
        return matched;
    }

    private static boolean isRowEmpty(List<RawCell> row) {
        for (RawCell cell : row) {
            if (cell.text() != null && !cell.text().isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static boolean isLikelyDoneColumn(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.equals("done") || lower.contains("completed") || lower.contains("hoàn thành") || lower.contains("hoàn tất");
    }
}
