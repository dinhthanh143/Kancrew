package com.kancrew.ai;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserStoryRepository extends JpaRepository<UserStory, UUID> {

    List<UserStory> findByProjectIdOrderByCreatedAtDesc(UUID projectId);

    Optional<UserStory> findByIdAndProjectId(UUID id, UUID projectId);
}
