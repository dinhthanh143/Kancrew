package com.kancrew.auth;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT rt FROM RefreshToken rt JOIN FETCH rt.user WHERE rt.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    Optional<RefreshToken> findByIdAndUserId(UUID id, UUID userId);

    List<RefreshToken> findByUserIdAndRevokedAtIsNullAndExpiresAtAfterOrderByLastUsedAtDesc(UUID userId, Instant now);

    @Modifying
    @Query("""
            UPDATE RefreshToken rt
            SET rt.revokedAt = :now, rt.revokedReason = :reason
            WHERE rt.familyId = :familyId AND rt.revokedAt IS NULL
            """)
    int revokeAllByFamilyId(
            @Param("familyId") UUID familyId,
            @Param("now") Instant now,
            @Param("reason") String reason
    );

    @Modifying
    @Query("""
            UPDATE RefreshToken rt
            SET rt.revokedAt = :now, rt.revokedReason = :reason
            WHERE rt.user.id = :userId AND rt.revokedAt IS NULL
            """)
    int revokeAllByUserId(
            @Param("userId") UUID userId,
            @Param("now") Instant now,
            @Param("reason") String reason
    );

    @Query("SELECT COUNT(DISTINCT rt.user.id) FROM RefreshToken rt WHERE rt.lastUsedAt >= :since")
    long countDistinctActiveUsersSince(@Param("since") Instant since);
}
