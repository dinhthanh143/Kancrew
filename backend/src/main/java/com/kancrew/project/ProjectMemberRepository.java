package com.kancrew.project;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
