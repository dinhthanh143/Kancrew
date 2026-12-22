package com.kancrew.board;

import com.kancrew.board.dto.ColumnResponse;
import com.kancrew.board.dto.CreateColumnRequest;
import com.kancrew.board.dto.ReorderColumnsRequest;
import com.kancrew.board.dto.UpdateColumnRequest;
import com.kancrew.common.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/columns")
public class ColumnController {

    private final ColumnService columnService;

    public ColumnController(ColumnService columnService) {
        this.columnService = columnService;
    }

    @GetMapping
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<List<ColumnResponse>>> listColumns(@PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(columnService.listColumns(projectId)));
    }

    @PostMapping
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<ColumnResponse>> createColumn(
            @PathVariable UUID projectId,
            @Valid @RequestBody CreateColumnRequest request
    ) {
        ColumnResponse created = columnService.createColumn(projectId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(created));
    }

    @PatchMapping("/{columnId}")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<ColumnResponse>> updateColumn(
            @PathVariable UUID projectId,
            @PathVariable UUID columnId,
            @Valid @RequestBody UpdateColumnRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(columnService.updateColumn(projectId, columnId, request)));
    }

    @RequestMapping(value = "/reorder", method = {RequestMethod.PUT, RequestMethod.PATCH})
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<List<ColumnResponse>>> reorderColumns(
            @PathVariable UUID projectId,
            @Valid @RequestBody ReorderColumnsRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(columnService.reorderColumns(projectId, request)));
    }

    @DeleteMapping("/{columnId}")
    @PreAuthorize("@projectAccessGuard.isOwner(#projectId)")
    public ResponseEntity<ApiResponse<Void>> deleteColumn(
            @PathVariable UUID projectId,
            @PathVariable UUID columnId
    ) {
        columnService.deleteColumn(projectId, columnId);
        return ResponseEntity.ok(ApiResponse.ok(null));
    }
}
