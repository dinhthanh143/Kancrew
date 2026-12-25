package com.kancrew.notifications.email;

import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.board.Task;
import com.kancrew.board.TaskRepository;
import com.kancrew.notifications.webhook.WebhookDeliveryService;
import com.kancrew.notifications.webhook.WebhookEventType;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectRole;
import com.kancrew.project.ProjectStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OverdueTaskDigestService {

    private final ProjectRepository projectRepository;
    private final TaskRepository taskRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    @Nullable
    private final WebhookDeliveryService webhookDeliveryService;
    private final Clock clock;

    @Autowired
    public OverdueTaskDigestService(
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            EmailService emailService,
            @Nullable WebhookDeliveryService webhookDeliveryService
    ) {
        this(
                projectRepository,
                taskRepository,
                projectMemberRepository,
                userRepository,
                emailService,
                webhookDeliveryService,
                Clock.systemUTC()
        );
    }

    OverdueTaskDigestService(
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            EmailService emailService,
            Clock clock
    ) {
        this(
                projectRepository,
                taskRepository,
                projectMemberRepository,
                userRepository,
                emailService,
                null,
                clock
        );
    }

    OverdueTaskDigestService(
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            EmailService emailService,
            @Nullable WebhookDeliveryService webhookDeliveryService,
            Clock clock
    ) {
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.webhookDeliveryService = webhookDeliveryService;
        this.clock = clock;
    }

    @Transactional
    public int sendDailyOverdueDigests() {
        Instant now = clock.instant();
        List<Project> activeProjects = projectRepository.findByStatus(ProjectStatus.ACTIVE);
        int dispatched = 0;

        for (Project project : activeProjects) {
            boolean emailEnabled = project.isEmailNotify();
            boolean webhookEnabled = webhookDeliveryService != null
                    && webhookDeliveryService.hasActiveSubscription(project.getId(), WebhookEventType.TASK_OVERDUE);
            if (!emailEnabled && !webhookEnabled) {
                continue;
            }
            List<Task> overdueTasks = taskRepository.findOverdueOpenTasks(project.getId(), now);
            if (overdueTasks.isEmpty()) {
                continue;
            }
            if (emailEnabled) {
                dispatched += dispatchProjectDigest(project, overdueTasks);
            }
            if (webhookEnabled) {
                dispatchOverdueWebhook(project, overdueTasks);
            }
        }
        return dispatched;
    }

    private void dispatchOverdueWebhook(Project project, List<Task> overdueTasks) {
        List<String> keys = overdueTasks.stream().map(Task::getTaskKey).limit(10).toList();
        String summary = String.format(
                "[%s] Cảnh báo %d công việc quá hạn: %s",
                project.getName(),
                overdueTasks.size(),
                String.join(", ", keys)
        );
        webhookDeliveryService.dispatchEvent(
                project.getId(),
                project.getName(),
                WebhookEventType.TASK_OVERDUE,
                summary,
                Map.of(
                        "overdueCount", overdueTasks.size(),
                        "taskKeys", keys
                )
        );
    }

    private int dispatchProjectDigest(Project project, List<Task> overdueTasks) {
        List<ProjectMember> members = projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(project.getId());
        if (members.isEmpty()) {
            return 0;
        }

        Set<UUID> userIds = members.stream().map(ProjectMember::getUserId).collect(Collectors.toSet());
        Map<UUID, User> usersById = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<OverdueTaskItem> allItems = new ArrayList<>(overdueTasks.size());
        Map<UUID, List<OverdueTaskItem>> itemsByAssignee = new LinkedHashMap<>();

        for (Task task : overdueTasks) {
            User assignee = task.getAssigneeId() != null ? usersById.get(task.getAssigneeId()) : null;
            OverdueTaskItem item = new OverdueTaskItem(
                    task.getTaskKey(),
                    task.getTitle(),
                    task.getDueDate(),
                    assignee != null ? assignee.getUsername() : null
            );
            allItems.add(item);
            if (task.getAssigneeId() != null) {
                itemsByAssignee.computeIfAbsent(task.getAssigneeId(), k -> new ArrayList<>()).add(item);
            }
        }

        int count = 0;
        for (ProjectMember member : members) {
            User user = usersById.get(member.getUserId());
            if (user == null || user.getStatus() == UserStatus.SUSPENDED) {
                continue;
            }

            List<OverdueTaskItem> itemsForRecipient = member.getRole() == ProjectRole.OWNER
                    ? allItems
                    : itemsByAssignee.getOrDefault(member.getUserId(), List.of());

            if (itemsForRecipient.isEmpty()) {
                continue;
            }

            EmailDeliveryResult res = emailService.sendOverdueDigestEmail(
                    user.getEmail(),
                    user.getFullName(),
                    project.getName(),
                    project.getId(),
                    itemsForRecipient
            );
            if (res == EmailDeliveryResult.SENT) {
                count++;
            }
        }
        return count;
    }
}
