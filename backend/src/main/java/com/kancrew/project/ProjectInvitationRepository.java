package com.kancrew.project;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProjectInvitationRepository extends JpaRepository<ProjectInvitation, UUID> {

    Optional<ProjectInvitation> findByTokenHash(String tokenHash);

    List<ProjectInvitation> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    boolean existsByProjectIdAndTargetEmailIgnoreCaseAndStatusAndExpiresAtAfter(
            UUID projectId,
            String targetEmail,
            InvitationStatus status,
            Instant now
    );

    @Query("""
            SELECT pi FROM ProjectInvitation pi
            WHERE pi.status = com.kancrew.project.InvitationStatus.PENDING
              AND pi.expiresAt > :now
              AND (LOWER(pi.targetEmail) = LOWER(:email)
                   OR (:username IS NOT NULL AND LOWER(pi.targetUsername) = LOWER(:username)))
            ORDER BY pi.createdAt DESC
            """)
    List<ProjectInvitation> findActivePendingForRecipient(
            @Param("email") String email,
            @Param("username") String username,
            @Param("now") Instant now
    );
}
