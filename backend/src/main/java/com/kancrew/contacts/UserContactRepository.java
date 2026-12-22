package com.kancrew.contacts;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserContactRepository extends JpaRepository<UserContact, UUID> {

    List<UserContact> findByOwnerUserIdOrderByGroupNameAscAliasNameAsc(UUID ownerUserId);

    List<UserContact> findByOwnerUserIdAndGroupNameIgnoreCase(UUID ownerUserId, String groupName);

    Optional<UserContact> findByIdAndOwnerUserId(UUID id, UUID ownerUserId);

    boolean existsByOwnerUserIdAndEmailIgnoreCase(UUID ownerUserId, String email);
}
