package com.kancrew.board;

import com.kancrew.board.dto.FlowMetricsResponse;
import com.kancrew.common.ApiResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/metrics")
public class FlowMetricsController {

    private final FlowMetricsService flowMetricsService;

    public FlowMetricsController(FlowMetricsService flowMetricsService) {
        this.flowMetricsService = flowMetricsService;
    }

    @GetMapping
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<FlowMetricsResponse>> getFlowMetrics(
            @PathVariable UUID projectId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer weeks
    ) {
        return ResponseEntity.ok(ApiResponse.ok(
                flowMetricsService.getProjectFlowMetrics(projectId, from, to, weeks)
        ));
    }
}
