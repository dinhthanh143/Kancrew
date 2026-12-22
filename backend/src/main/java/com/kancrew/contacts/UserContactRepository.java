package com.kancrew.contacts;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UserContactRepository extends JpaRepository<UserContact, UUID> {

    List<UserContact> findByOwnerUserIdAndGroupNameIgnoreCase(UUID ownerUserId, String groupName);
}
