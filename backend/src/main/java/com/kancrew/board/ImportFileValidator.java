package com.kancrew.board;

import com.kancrew.board.dto.ImportSourceType;
import com.kancrew.common.FieldErrorDetail;
import com.kancrew.common.exception.ApiException;
import com.kancrew.common.exception.BadRequestException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class ImportFileValidator {

    public static final long MAX_FILE_SIZE_BYTES = 5L * 1024L * 1024L;

    private static final Set<String> JSON_MIME_TYPES = Set.of(
            "application/json",
            "text/json",
            "text/plain",
            "application/octet-stream"
    );

    private static final Set<String> CSV_MIME_TYPES = Set.of(
            "text/csv",
            "application/csv",
            "text/plain",
            "application/vnd.ms-excel",
            "application/octet-stream"
    );

    private static final Set<String> XLSX_MIME_TYPES = Set.of(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/zip",
            "application/x-zip-compressed",
            "application/octet-stream"
    );

    public record ValidatedFile(
            String fileName,
            ImportSourceType sourceType,
            byte[] content,
            String mimeType
    ) {
    }

    public ValidatedFile validate(MultipartFile file, ImportSourceType requestedType) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BadRequestException(
                    "EMPTY_IMPORT_FILE",
                    "Uploaded file must not be empty",
                    List.of(new FieldErrorDetail("file", "File must not be empty", "NotEmpty"))
            );
        }

        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new ApiException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "FILE_TOO_LARGE",
                    "File size exceeds maximum limit of 5MB",
                    List.of(new FieldErrorDetail("file", "File size must be <= 5MB", "MaxFileSize"))
            ) {};
        }

        String fileName = sanitizeFileName(file.getOriginalFilename());
        ImportSourceType detectedType = detectSourceTypeFromExtension(fileName);
        if (requestedType != null && requestedType != detectedType) {
            throw new BadRequestException(
                    "SOURCE_TYPE_MISMATCH",
                    "File extension does not match requested import source type",
                    List.of(new FieldErrorDetail("sourceType", "Expected " + detectedType + " for " + fileName, "Mismatch"))
            );
        }

        String normalizedMime = normalizeMimeType(file.getContentType());
        validateMimeType(detectedType, normalizedMime);

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("UNREADABLE_IMPORT_FILE", "Could not read uploaded file");
        }

        if (bytes.length == 0) {
            throw new BadRequestException("EMPTY_IMPORT_FILE", "Uploaded file must not be empty");
        }
        if (bytes.length > MAX_FILE_SIZE_BYTES) {
            throw new ApiException(
                    HttpStatus.PAYLOAD_TOO_LARGE,
                    "FILE_TOO_LARGE",
                    "File size exceeds maximum limit of 5MB"
            ) {};
        }

        validateMagicAndContentSignature(detectedType, bytes);
        return new ValidatedFile(fileName, detectedType, bytes, normalizedMime);
    }

    private String sanitizeFileName(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new BadRequestException("INVALID_FILE_NAME", "File name is required");
        }
        String base = originalFilename.replace('\\', '/');
        int lastSlash = base.lastIndexOf('/');
        String clean = lastSlash >= 0 ? base.substring(lastSlash + 1) : base;
        clean = clean.trim();
        if (clean.isEmpty()) {
            throw new BadRequestException("INVALID_FILE_NAME", "File name is required");
        }
        return clean;
    }

    private ImportSourceType detectSourceTypeFromExtension(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".json")) {
            return ImportSourceType.TRELLO_JSON;
        }
        if (lower.endsWith(".csv")) {
            return ImportSourceType.CSV;
        }
        if (lower.endsWith(".xlsx")) {
            return ImportSourceType.XLSX;
        }
        throw new BadRequestException(
                "UNSUPPORTED_FILE_EXTENSION",
                "Only .json (Trello), .csv, and .xlsx files are supported",
                List.of(new FieldErrorDetail("file", "Unsupported extension; allowed: .json, .csv, .xlsx", "UnsupportedType"))
        );
    }

    private String normalizeMimeType(String rawContentType) {
        if (rawContentType == null || rawContentType.isBlank()) {
            return "application/octet-stream";
        }
        int semicolon = rawContentType.indexOf(';');
        String base = semicolon >= 0 ? rawContentType.substring(0, semicolon) : rawContentType;
        return base.trim().toLowerCase(Locale.ROOT);
    }

    private void validateMimeType(ImportSourceType type, String mimeType) {
        boolean allowed = switch (type) {
            case TRELLO_JSON -> JSON_MIME_TYPES.contains(mimeType);
            case CSV -> CSV_MIME_TYPES.contains(mimeType);
            case XLSX -> XLSX_MIME_TYPES.contains(mimeType);
        };
        if (!allowed) {
            throw new BadRequestException(
                    "INVALID_MIME_TYPE",
                    "MIME type '" + mimeType + "' is not allowed for " + type,
                    List.of(new FieldErrorDetail("file", "Invalid MIME type: " + mimeType, "InvalidMimeType"))
            );
        }
    }

    private void validateMagicAndContentSignature(ImportSourceType type, byte[] bytes) {
        switch (type) {
            case XLSX -> {
                if (!hasZipSignature(bytes)) {
                    throw new BadRequestException(
                            "INVALID_XLSX_SIGNATURE",
                            "File does not appear to be a valid .xlsx archive"
                    );
                }
            }
            case TRELLO_JSON -> {
                rejectBinaryNullBytes(bytes, "JSON");
                String head = stripBom(new String(bytes, 0, Math.min(bytes.length, 1024), StandardCharsets.UTF_8)).trim();
                if (!(head.startsWith("{") || head.startsWith("["))) {
                    throw new BadRequestException(
                            "INVALID_JSON_CONTENT",
                            "File content does not appear to be valid JSON"
                    );
                }
            }
            case CSV -> {
                rejectBinaryNullBytes(bytes, "CSV");
                if (hasZipSignature(bytes)) {
                    throw new BadRequestException("INVALID_CSV_CONTENT", "Binary archive disguised as CSV is not allowed");
                }
                String head = stripBom(new String(bytes, 0, Math.min(bytes.length, 512), StandardCharsets.UTF_8))
                        .trim()
                        .toLowerCase(Locale.ROOT);
                if (head.startsWith("<!doctype") || head.startsWith("<html") || head.startsWith("<script")) {
                    throw new BadRequestException("INVALID_CSV_CONTENT", "HTML or script content is not allowed in CSV");
                }
            }
        }
    }

    private static boolean hasZipSignature(byte[] bytes) {
        return bytes.length >= 4
                && bytes[0] == 0x50
                && bytes[1] == 0x4B
                && bytes[2] == 0x03
                && bytes[3] == 0x04;
    }

    private static void rejectBinaryNullBytes(byte[] bytes, String label) {
        int scanLen = Math.min(bytes.length, 8192);
        for (int i = 0; i < scanLen; i++) {
            if (bytes[i] == 0x00) {
                throw new BadRequestException("INVALID_" + label + "_CONTENT", "Binary bytes detected in " + label + " file");
            }
        }
    }

    private static String stripBom(String text) {
        return (!text.isEmpty() && text.charAt(0) == '\uFEFF') ? text.substring(1) : text;
    }
}
