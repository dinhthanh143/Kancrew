package com.kancrew.board;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaskRepository extends JpaRepository<Task, UUID> {

    Optional<Task> findByIdAndProjectId(UUID id, UUID projectId);

    List<Task> findByProjectIdOrderByColumnIdAscPositionAsc(UUID projectId);

    List<Task> findByProjectIdAndColumnIdOrderByPositionAsc(UUID projectId, UUID columnId);

    List<Task> findByAssigneeIdAndProjectIdIn(UUID assigneeId, Collection<UUID> projectIds);

    @Query("SELECT t.taskKey FROM Task t WHERE t.projectId = :projectId")
    List<String> findTaskKeysByProjectId(@Param("projectId") UUID projectId);
}
