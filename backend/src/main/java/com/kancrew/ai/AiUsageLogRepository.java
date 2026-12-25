package com.kancrew.ai;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AiUsageLogRepository extends JpaRepository<AiUsageLog, UUID>, JpaSpecificationExecutor<AiUsageLog> {

    @Query("""
            SELECT COALESCE(SUM(l.promptTokens + l.completionTokens), 0)
            FROM AiUsageLog l
            WHERE l.projectId = :projectId
              AND l.createdAt >= :since
            """)
    long sumTokensUsedByProjectSince(@Param("projectId") UUID projectId, @Param("since") Instant since);

    @Query("""
            SELECT l.projectId, COALESCE(SUM(l.promptTokens + l.completionTokens), 0)
            FROM AiUsageLog l
            WHERE l.projectId IN :projectIds
              AND l.createdAt >= :since
            GROUP BY l.projectId
            """)
    List<Object[]> sumTokensByProjectIdsSince(
            @Param("projectIds") Collection<UUID> projectIds,
            @Param("since") Instant since
    );

    long countByCreatedAtGreaterThanEqual(Instant since);

    long countByCreatedAtGreaterThanEqualAndStatusIn(Instant since, Collection<AiUsageStatus> statuses);

    @Query("""
            SELECT COALESCE(SUM(l.promptTokens + l.completionTokens), 0),
                   COALESCE(SUM(l.estimatedCostUsd), 0)
            FROM AiUsageLog l
            WHERE l.createdAt >= :since
            """)
    List<Object[]> sumTokensAndCostSince(@Param("since") Instant since);

    List<AiUsageLog> findByCreatedAtGreaterThanEqualAndCreatedAtLessThanEqualOrderByCreatedAtDesc(
            Instant from,
            Instant to
    );
}
