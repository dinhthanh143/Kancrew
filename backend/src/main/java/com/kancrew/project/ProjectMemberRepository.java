package com.kancrew.project;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectMemberRepository extends JpaRepository<ProjectMember, UUID> {

    boolean existsByProjectIdAndUserId(UUID projectId, UUID userId);

    Optional<ProjectMember> findByProjectIdAndUserId(UUID projectId, UUID userId);

    List<ProjectMember> findByUserId(UUID userId);

    List<ProjectMember> findByProjectIdOrderByJoinedAtAsc(UUID projectId);

    long countByProjectId(UUID projectId);

    /**
     * Locks all member rows for a project in deterministic ID order (SELECT ... FOR UPDATE)
     * so concurrent owner demotions or removals serialize cleanly without deadlocks.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pm FROM ProjectMember pm WHERE pm.projectId = :projectId ORDER BY pm.id ASC")
    List<ProjectMember> findAllByProjectIdForUpdate(@Param("projectId") UUID projectId);

    /**
     * Returns [userId, sharedProjectCount] strictly for users sharing at least one project
     * with the given user (Anti-Enumeration: never queries unrelated system users).
     */
    @Query("""
            SELECT pm2.userId, COUNT(DISTINCT pm1.projectId)
            FROM ProjectMember pm1
            JOIN ProjectMember pm2 ON pm1.projectId = pm2.projectId
            WHERE pm1.userId = :userId AND pm2.userId <> :userId
            GROUP BY pm2.userId
            ORDER BY COUNT(DISTINCT pm1.projectId) DESC
            """)
    List<Object[]> findRecentCollaboratorCounts(@Param("userId") UUID userId);

    @Query("SELECT pm.projectId, COUNT(pm) FROM ProjectMember pm WHERE pm.projectId IN :projectIds GROUP BY pm.projectId")
    List<Object[]> countMembersByProjectIds(@Param("projectIds") Collection<UUID> projectIds);
}
