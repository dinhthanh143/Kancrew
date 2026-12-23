package com.kancrew.board.dto;

import java.util.List;
import java.util.UUID;

public record ImportPreviewResponse(
        UUID projectId,
        ImportSourceType sourceType,
        String fileName,
        long fileSizeBytes,
        List<String> detectedHeaders,
        ImportColumnMapping appliedMapping,
        int totalRows,
        int validRows,
        int warningRows,
        int invalidRows,
        int skippedArchivedCount,
        List<ImportPreviewColumn> columns,
        List<ImportPreviewRow> rows
) {
}
