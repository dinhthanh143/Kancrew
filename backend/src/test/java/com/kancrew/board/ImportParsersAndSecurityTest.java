package com.kancrew.board;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.kancrew.board.ImportFileValidator.ValidatedFile;
import com.kancrew.board.ImportSpreadsheetParser.ParsedSpreadsheet;
import com.kancrew.board.TrelloImportParser.ParsedTrelloBoard;
import com.kancrew.board.dto.ImportColumnMapping;
import com.kancrew.board.dto.ImportSourceType;
import com.kancrew.common.exception.ApiException;
import com.kancrew.common.exception.BadRequestException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImportParsersAndSecurityTest {

    private final FormulaInjectionSanitizer sanitizer = new FormulaInjectionSanitizer();
    private final ImportFileValidator validator = new ImportFileValidator();
    private final TrelloImportParser trelloParser = new TrelloImportParser(new ObjectMapper(), sanitizer);
    private final ImportSpreadsheetParser spreadsheetParser = new ImportSpreadsheetParser(sanitizer);

    @Test
    void sanitizerNeutralizesAllSpreadsheetFormulaPrefixes() {
        assertThat(sanitizer.sanitize("=CMD|'/C calc'!A0").value()).isEqualTo("CMD|'/C calc'!A0");
        assertThat(sanitizer.sanitize("=CMD|'/C calc'!A0").neutralized()).isTrue();
        assertThat(sanitizer.sanitize("  +1+1").value()).isEqualTo("1+1");
        assertThat(sanitizer.sanitize("-2+3").value()).isEqualTo("2+3");
        assertThat(sanitizer.sanitize("@SUM(A1:A2)").value()).isEqualTo("SUM(A1:A2)");
        assertThat(sanitizer.sanitize("\t=+-@HYPERLINK(\"http://evil\")").value())
                .isEqualTo("HYPERLINK(\"http://evil\")");
        assertThat(sanitizer.sanitize("Normal Task Title").neutralized()).isFalse();
        assertThat(sanitizer.sanitize("Normal Task Title").value()).isEqualTo("Normal Task Title");
    }

    @Test
    void fileValidatorEnforcesSizeMimeExtensionAndMagicBytes() throws IOException {
        byte[] oversized = new byte[(int) ImportFileValidator.MAX_FILE_SIZE_BYTES + 1];
        MockMultipartFile tooLarge = new MockMultipartFile("file", "board.json", "application/json", oversized);
        assertThatThrownBy(() -> validator.validate(tooLarge, ImportSourceType.TRELLO_JSON))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));

        MockMultipartFile badExt = new MockMultipartFile("file", "macros.xlsm", "application/vnd.ms-excel", "data".getBytes());
        assertThatThrownBy(() -> validator.validate(badExt, null))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("UNSUPPORTED_FILE_EXTENSION"));

        MockMultipartFile htmlMime = new MockMultipartFile("file", "board.csv", "text/html", "title,column\na,b".getBytes());
        assertThatThrownBy(() -> validator.validate(htmlMime, ImportSourceType.CSV))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_MIME_TYPE"));

        MockMultipartFile fakeXlsx = new MockMultipartFile(
                "file",
                "fake.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                "not a zip".getBytes(StandardCharsets.UTF_8)
        );
        assertThatThrownBy(() -> validator.validate(fakeXlsx, ImportSourceType.XLSX))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_XLSX_SIGNATURE"));

        MockMultipartFile htmlInCsv = new MockMultipartFile("file", "evil.csv", "text/csv", "<html><script>1</script></html>".getBytes());
        assertThatThrownBy(() -> validator.validate(htmlInCsv, ImportSourceType.CSV))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> assertThat(((BadRequestException) ex).getCode()).isEqualTo("INVALID_CSV_CONTENT"));

        byte[] realXlsxBytes = buildRealXlsxBytes();
        MockMultipartFile validXlsx = new MockMultipartFile(
                "file",
                "tasks.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                realXlsxBytes
        );
        ValidatedFile validated = validator.validate(validXlsx, null);
        assertThat(validated.sourceType()).isEqualTo(ImportSourceType.XLSX);
    }

    @Test
    void trelloParserMapsListsCardsChecklistsDueDatesAndSkipsClosed() {
        String trelloJson = """
                {
                  "lists": [
                    {"id": "l1", "name": "To Do", "closed": false, "pos": 1},
                    {"id": "l2", "name": "Done", "closed": false, "pos": 2},
                    {"id": "l3", "name": "Archived List", "closed": true, "pos": 3}
                  ],
                  "checklists": [
                    {
                      "id": "cl1",
                      "idCard": "c1",
                      "checkItems": [
                        {"name": "Step B", "state": "incomplete", "pos": 2},
                        {"name": "Step A", "state": "complete", "pos": 1}
                      ]
                    }
                  ],
                  "cards": [
                    {
                      "id": "c1",
                      "idList": "l1",
                      "name": "Build Import API",
                      "desc": "Support Trello JSON",
                      "due": "2026-12-30T10:00:00Z",
                      "labels": [{"name": "High", "color": "orange"}],
                      "idChecklists": ["cl1"],
                      "closed": false,
                      "pos": 1
                    },
                    {
                      "id": "c2",
                      "idList": "l2",
                      "name": "Old Archived Card",
                      "closed": true,
                      "pos": 2
                    },
                    {
                      "id": "c3",
                      "idList": "missing-list",
                      "name": "=CMD|calc",
                      "due": "bad-date",
                      "closed": false,
                      "pos": 3
                    }
                  ]
                }
                """;

        ParsedTrelloBoard parsed = trelloParser.parse(
                trelloJson.getBytes(StandardCharsets.UTF_8),
                Set.of("to do", "done")
        );

        assertThat(parsed.skippedArchivedCount()).isEqualTo(1);
        assertThat(parsed.rows()).hasSize(2);
        assertThat(parsed.rows().get(0).title()).isEqualTo("Build Import API");
        assertThat(parsed.rows().get(0).columnName()).isEqualTo("To Do");
        assertThat(parsed.rows().get(0).priority()).isEqualTo(TaskPriority.HIGH);
        assertThat(parsed.rows().get(0).dueDate()).isEqualTo(Instant.parse("2026-12-30T10:00:00Z"));
        assertThat(parsed.rows().get(0).subtasks()).hasSize(2);
        assertThat(parsed.rows().get(0).subtasks().get(0).title()).isEqualTo("Step A");
        assertThat(parsed.rows().get(0).subtasks().get(0).completed()).isTrue();

        assertThat(parsed.rows().get(1).title()).isEqualTo("CMD|calc");
        assertThat(parsed.rows().get(1).formulaSanitized()).isTrue();
        assertThat(parsed.rows().get(1).columnName()).isEqualTo("Backlog");
        assertThat(parsed.rows().get(1).warnings()).hasSize(3);
    }

    @Test
    void spreadsheetParserHandlesCsvWithBomFormulaInjectionAndXlsxWorkbooks() throws IOException {
        String csv = "\uFEFFTitle;Column;Priority;Due Date;Assignee\r\n"
                + "\"=CMD|'/C calc'!A0\";Doing;HIGH;30/12/2026;@minhanh\r\n"
                + ";To Do;INVALID_PRIO;not-a-date;unknown_user\r\n";

        ParsedSpreadsheet csvParsed = spreadsheetParser.parse(
                csv.getBytes(StandardCharsets.UTF_8),
                ImportSourceType.CSV,
                null,
                Set.of("doing", "to do"),
                "Backlog",
                Map.of("minhanh", "minhanh")
        );

        assertThat(csvParsed.rows()).hasSize(2);
        assertThat(csvParsed.rows().get(0).title()).isEqualTo("CMD|'/C calc'!A0");
        assertThat(csvParsed.rows().get(0).formulaSanitized()).isTrue();
        assertThat(csvParsed.rows().get(0).valid()).isTrue();
        assertThat(csvParsed.rows().get(0).assigneeUsername()).isEqualTo("minhanh");
        assertThat(csvParsed.rows().get(0).dueDate()).isEqualTo(Instant.parse("2026-12-30T00:00:00Z"));

        assertThat(csvParsed.rows().get(1).valid()).isFalse();
        assertThat(csvParsed.rows().get(1).priority()).isEqualTo(TaskPriority.MEDIUM);
        assertThat(csvParsed.rows().get(1).assigneeUsername()).isNull();
        assertThat(csvParsed.rows().get(1).warnings()).hasSizeGreaterThanOrEqualTo(3);

        // XLSX with custom mapping + formula cell
        byte[] xlsxBytes = buildRealXlsxBytes();
        ParsedSpreadsheet xlsxParsed = spreadsheetParser.parse(
                xlsxBytes,
                ImportSourceType.XLSX,
                new ImportColumnMapping("Task Name", "Stage", null, "Level", null, "Hours", null),
                Set.of("review"),
                "Backlog",
                Map.of()
        );

        assertThat(xlsxParsed.rows()).hasSize(2);
        assertThat(xlsxParsed.rows().get(0).title()).isEqualTo("Write Import Specs");
        assertThat(xlsxParsed.rows().get(0).columnName()).isEqualTo("Review");
        assertThat(xlsxParsed.rows().get(0).priority()).isEqualTo(TaskPriority.URGENT);
        assertThat(xlsxParsed.rows().get(1).formulaSanitized()).isTrue();
    }

    private byte[] buildRealXlsxBytes() throws IOException {
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Tasks");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Task Name");
            header.createCell(1).setCellValue("Stage");
            header.createCell(2).setCellValue("Level");
            header.createCell(3).setCellValue("Hours");

            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Write Import Specs");
            r1.createCell(1).setCellValue("Review");
            r1.createCell(2).setCellValue("URGENT");
            r1.createCell(3).setCellValue(4.5);

            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellFormula("1+1");
            r2.createCell(1).setCellValue("Backlog");
            r2.createCell(2).setCellValue("LOW");
            r2.createCell(3).setCellValue(2.0);

            wb.write(out);
            return out.toByteArray();
        }
    }
}
