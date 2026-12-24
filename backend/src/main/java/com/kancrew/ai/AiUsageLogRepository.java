package com.kancrew.ai;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface AiUsageLogRepository extends JpaRepository<AiUsageLog, UUID> {

    @Query("""
            SELECT COALESCE(SUM(l.promptTokens + l.completionTokens), 0)
            FROM AiUsageLog l
            WHERE l.projectId = :projectId
              AND l.createdAt >= :since
            """)
    long sumTokensUsedByProjectSince(@Param("projectId") UUID projectId, @Param("since") Instant since);
}
