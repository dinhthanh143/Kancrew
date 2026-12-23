package com.kancrew.board;

import com.kancrew.board.dto.ImportCommitRequest;
import com.kancrew.board.dto.ImportCommitResponse;
import com.kancrew.board.dto.ImportPreviewResponse;
import com.kancrew.board.dto.ImportSourceType;
import com.kancrew.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/import")
public class ImportController {

    private final ImportService importService;

    public ImportController(ImportService importService) {
        this.importService = importService;
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<ImportPreviewResponse>> previewImport(
            @PathVariable UUID projectId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(required = false) ImportSourceType sourceType,
            @RequestParam(required = false) String mappingJson
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                importService.previewImport(projectId, file, sourceType, mappingJson)
        ));
    }

    @PostMapping("/commit")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<ImportCommitResponse>> commitImport(
            @PathVariable UUID projectId,
            @Valid @RequestBody ImportCommitRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(importService.commitImport(projectId, request)));
    }
}
