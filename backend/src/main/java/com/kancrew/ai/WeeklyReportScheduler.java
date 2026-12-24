package com.kancrew.ai;

import com.kancrew.project.Project;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
public class WeeklyReportScheduler {

    private final ProjectRepository projectRepository;
    private final WeeklyReportService weeklyReportService;

    public WeeklyReportScheduler(
            ProjectRepository projectRepository,
            WeeklyReportService weeklyReportService
    ) {
        this.projectRepository = projectRepository;
        this.weeklyReportService = weeklyReportService;
    }

    @Scheduled(cron = "${kancrew.ai.weekly-report-cron:0 0 8 * * MON}", zone = "Asia/Ho_Chi_Minh")
    public void runMondayMorningReports() {
        List<Project> activeProjects = projectRepository.findByStatus(ProjectStatus.ACTIVE);
        log.info("Starting scheduled weekly reports for {} active projects", activeProjects.size());
        for (Project project : activeProjects) {
            try {
                weeklyReportService.generateScheduledReport(project.getId());
            } catch (Exception ex) {
                log.warn("Scheduled weekly report failed for projectId={} reason={}",
                        project.getId(), ex.getMessage());
            }
        }
    }
}
