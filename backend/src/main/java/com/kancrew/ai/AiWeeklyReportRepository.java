package com.kancrew.ai;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiWeeklyReportRepository extends JpaRepository<AiWeeklyReport, UUID> {

    List<AiWeeklyReport> findTop20ByProjectIdOrderByCreatedAtDesc(UUID projectId);

    Optional<AiWeeklyReport> findFirstByProjectIdAndTriggerTypeOrderByCreatedAtDesc(
            UUID projectId,
            WeeklyReportTriggerType triggerType
    );
}
