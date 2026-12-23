package com.kancrew.board;

import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.board.dto.CommentResponse;
import com.kancrew.board.dto.CreateCommentRequest;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.notifications.AppNotification;
import com.kancrew.notifications.NotificationRepository;
import com.kancrew.project.ProjectMember;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.security.ProjectAccessGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class CommentService {

    private static final Pattern MENTION_PATTERN =
            Pattern.compile("(?:^|[^a-zA-Z0-9._-])@([a-z0-9._-]{3,30})(?![a-zA-Z0-9._-])");

    private final CommentRepository commentRepository;
    private final TaskRepository taskRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final NotificationRepository notificationRepository;
    private final ActivityLogService activityLogService;
    private final ProjectAccessGuard projectAccessGuard;

    public CommentService(
            CommentRepository commentRepository,
            TaskRepository taskRepository,
            ProjectMemberRepository projectMemberRepository,
            UserRepository userRepository,
            NotificationRepository notificationRepository,
            ActivityLogService activityLogService,
            ProjectAccessGuard projectAccessGuard
    ) {
        this.commentRepository = commentRepository;
        this.taskRepository = taskRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.userRepository = userRepository;
        this.notificationRepository = notificationRepository;
        this.activityLogService = activityLogService;
        this.projectAccessGuard = projectAccessGuard;
    }

    @Transactional(readOnly = true)
    public List<CommentResponse> listComments(UUID projectId, UUID taskId) {
        projectAccessGuard.requireMembership(projectId);
        taskRepository.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("TASK_NOT_FOUND", "Task not found"));

        List<TaskComment> comments = commentRepository.findByTaskIdOrderByCreatedAtAsc(taskId);
        if (comments.isEmpty()) {
            return List.of();
        }
        Set<UUID> authorIds = comments.stream().map(TaskComment::getUserId).collect(Collectors.toSet());
        Map<UUID, User> usersById = userRepository.findAllById(authorIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        return comments.stream()
                .map(c -> toResponse(c, usersById.get(c.getUserId()), extractMentionTokens(c.getContent())))
                .toList();
    }

    @Transactional
    public CommentResponse addComment(UUID projectId, UUID taskId, UUID authorUserId, CreateCommentRequest request) {
        projectAccessGuard.requireEditor(projectId);
        Task task = taskRepository.findByIdAndProjectId(taskId, projectId)
                .orElseThrow(() -> new ResourceNotFoundException("TASK_NOT_FOUND", "Task not found"));

        String content = request.content() == null ? "" : request.content().trim();
        if (content.isEmpty()) {
            throw new BadRequestException("INVALID_COMMENT_CONTENT", "Comment content must not be blank");
        }

        TaskComment comment = new TaskComment();
        comment.setTaskId(taskId);
        comment.setUserId(authorUserId);
        comment.setContent(content);
        TaskComment saved = commentRepository.save(comment);

        // Dual-Scope RBAC: only match @mentions among members belonging to this project
        List<ProjectMember> projectMembers = projectMemberRepository.findByProjectIdOrderByJoinedAtAsc(projectId);
        List<UUID> memberUserIds = projectMembers.stream().map(ProjectMember::getUserId).distinct().toList();
        Map<UUID, User> membersById = userRepository.findAllById(memberUserIds).stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<String, User> membersByUsername = membersById.values().stream()
                .collect(Collectors.toMap(u -> u.getUsername().toLowerCase(Locale.ROOT), Function.identity(), (a, b) -> a));

        User author = membersById.get(authorUserId);
        String authorUsername = author != null ? author.getUsername() : "member";

        List<String> parsedTokens = extractMentionTokens(content);
        List<String> notifiedUsernames = new ArrayList<>();
        List<AppNotification> notifications = new ArrayList<>();
        String snippet = content.length() > 120 ? content.substring(0, 120) + "..." : content;

        for (String token : parsedTokens) {
            User target = membersByUsername.get(token);
            if (target == null || target.getId().equals(authorUserId)) {
                continue;
            }
            notifiedUsernames.add(target.getUsername());
            AppNotification notification = new AppNotification();
            notification.setUserId(target.getId());
            notification.setType("COMMENT_MENTION");
            notification.setTitle("@" + authorUsername + " đã nhắc bạn trong " + task.getTaskKey());
            notification.setBody(snippet);
            notification.setLink("/projects/" + projectId + "/board?task=" + taskId);
            notification.setRead(false);
            notifications.add(notification);
        }

        if (!notifications.isEmpty()) {
            notificationRepository.saveAll(notifications);
        }

        activityLogService.record(
                projectId,
                taskId,
                authorUserId,
                ActivityActorType.USER,
                "COMMENT_ADDED",
                Map.of("mentionedUsernames", notifiedUsernames)
        );

        return toResponse(saved, author, notifiedUsernames);
    }

    public List<String> extractMentionTokens(String content) {
        if (content == null || content.isBlank()) {
            return List.of();
        }
        Set<String> tokens = new LinkedHashSet<>();
        Matcher matcher = MENTION_PATTERN.matcher(content);
        while (matcher.find()) {
            tokens.add(matcher.group(1).toLowerCase(Locale.ROOT));
        }
        return List.copyOf(tokens);
    }

    private CommentResponse toResponse(TaskComment comment, User author, List<String> mentions) {
        return new CommentResponse(
                comment.getId(),
                comment.getTaskId(),
                comment.getUserId(),
                author != null ? author.getUsername() : "unknown",
                author != null ? author.getFullName() : "Unknown User",
                comment.getContent(),
                mentions,
                comment.getCreatedAt()
        );
    }
}
