package com.kancrew.board;

import com.kancrew.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tasks")
public class Task extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "column_id", nullable = false)
    private UUID columnId;

    @Column(name = "story_id")
    private UUID storyId;

    @Column(name = "assignee_id")
    private UUID assigneeId;

    @Column(name = "task_key", nullable = false, length = 20)
    private String taskKey;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "priority", nullable = false, length = 15)
    private TaskPriority priority = TaskPriority.MEDIUM;

    @Column(name = "due_date")
    private Instant dueDate;

    @Column(name = "estimate_hours", precision = 5, scale = 2)
    private BigDecimal estimateHours;

    @Column(name = "position", nullable = false)
    private int position;

    @Column(name = "is_blocked", nullable = false)
    private boolean blocked;

    @Column(name = "blocked_reason", columnDefinition = "TEXT")
    private String blockedReason;

    @Column(name = "created_by_ai", nullable = false)
    private boolean createdByAi;

    @Column(name = "moved_to_column_at", nullable = false)
    private Instant movedToColumnAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Override
    @PrePersist
    protected void onPrePersist() {
        super.onPrePersist();
        if (this.movedToColumnAt == null) {
            this.movedToColumnAt = Instant.now();
        }
    }
}
