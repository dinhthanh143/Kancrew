package com.kancrew.ai;

import com.kancrew.ai.dto.WeeklyReportResponse;
import com.kancrew.common.ApiResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/projects/{projectId}/ai/weekly-reports")
public class WeeklyReportController {

    private final WeeklyReportService weeklyReportService;

    public WeeklyReportController(WeeklyReportService weeklyReportService) {
        this.weeklyReportService = weeklyReportService;
    }

    @GetMapping
    @PreAuthorize("@projectAccessGuard.canView(#projectId)")
    public ResponseEntity<ApiResponse<List<WeeklyReportResponse>>> listReports(@PathVariable UUID projectId) {
        return ResponseEntity.ok(ApiResponse.ok(weeklyReportService.listReports(projectId)));
    }

    @PostMapping("/generate")
    @PreAuthorize("@projectAccessGuard.canEdit(#projectId)")
    public ResponseEntity<ApiResponse<WeeklyReportResponse>> generateOnDemand(@PathVariable UUID projectId) {
        WeeklyReportResponse generated = weeklyReportService.generateOnDemandReport(projectId);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(generated));
    }
}
