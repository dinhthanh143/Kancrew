package com.kancrew.admin;

import com.kancrew.admin.dto.AdminAiKillSwitchResponse;
import com.kancrew.admin.dto.AdminAiSummaryResponse;
import com.kancrew.admin.dto.AdminAiSummaryResponse.DailyAiStat;
import com.kancrew.admin.dto.AdminAiSummaryResponse.ProjectAiStat;
import com.kancrew.admin.dto.AdminAiUsageLogResponse;
import com.kancrew.admin.dto.AdminAuditLogResponse;
import com.kancrew.admin.dto.AdminOverviewResponse;
import com.kancrew.admin.dto.AdminProjectMetadataResponse;
import com.kancrew.admin.dto.AdminUserResponse;
import com.kancrew.admin.dto.UpdateKillSwitchRequest;
import com.kancrew.admin.dto.UpdateProjectAiConfigRequest;
import com.kancrew.admin.dto.UpdateUserRoleRequest;
import com.kancrew.admin.dto.UpdateUserStatusRequest;
import com.kancrew.ai.AiFeature;
import com.kancrew.ai.AiUsageLog;
import com.kancrew.ai.AiUsageLogRepository;
import com.kancrew.ai.AiUsageStatus;
import com.kancrew.auth.RefreshTokenRepository;
import com.kancrew.auth.RefreshTokenService;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.auth.UserStatus;
import com.kancrew.board.TaskRepository;
import com.kancrew.common.PageResponse;
import com.kancrew.common.exception.BadRequestException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.project.Project;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.project.ProjectStatus;
import jakarta.persistence.criteria.Predicate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class AdminService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final List<AiUsageStatus> ERROR_OR_FALLBACK_STATUSES =
            List.of(AiUsageStatus.FAILED, AiUsageStatus.FALLBACK);

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenService refreshTokenService;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final TaskRepository taskRepository;
    private final AiUsageLogRepository aiUsageLogRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final SecurityAuditLogRepository securityAuditLogRepository;
    private final SecurityAuditService securityAuditService;
    private final Clock clock;

    @Autowired
    public AdminService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            RefreshTokenService refreshTokenService,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            TaskRepository taskRepository,
            AiUsageLogRepository aiUsageLogRepository,
            SystemSettingRepository systemSettingRepository,
            SecurityAuditLogRepository securityAuditLogRepository,
            SecurityAuditService securityAuditService
    ) {
        this(
                userRepository,
                refreshTokenRepository,
                refreshTokenService,
                projectRepository,
                projectMemberRepository,
                taskRepository,
                aiUsageLogRepository,
                systemSettingRepository,
                securityAuditLogRepository,
                securityAuditService,
                Clock.systemUTC()
        );
    }

    AdminService(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            RefreshTokenService refreshTokenService,
            ProjectRepository projectRepository,
            ProjectMemberRepository projectMemberRepository,
            TaskRepository taskRepository,
            AiUsageLogRepository aiUsageLogRepository,
            SystemSettingRepository systemSettingRepository,
            SecurityAuditLogRepository securityAuditLogRepository,
            SecurityAuditService securityAuditService,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.refreshTokenService = refreshTokenService;
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.taskRepository = taskRepository;
        this.aiUsageLogRepository = aiUsageLogRepository;
        this.systemSettingRepository = systemSettingRepository;
        this.securityAuditLogRepository = securityAuditLogRepository;
        this.securityAuditService = securityAuditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AdminOverviewResponse getOverview() {
        Instant now = clock.instant();
        Instant dayAgo = now.minus(Duration.ofHours(24));
        Instant thirtyDaysAgo = now.minus(Duration.ofDays(30));

        long totalUsers = userRepository.count();
        long activeUsers = userRepository.countByStatus(UserStatus.ACTIVE);
        long suspendedUsers = userRepository.countByStatus(UserStatus.SUSPENDED);
        long dau = refreshTokenRepository.countDistinctActiveUsersSince(dayAgo);
        long mau = refreshTokenRepository.countDistinctActiveUsersSince(thirtyDaysAgo);

        long totalProjects = projectRepository.count();
        long activeProjects = projectRepository.countByStatus(ProjectStatus.ACTIVE);
        long archivedProjects = projectRepository.countByStatus(ProjectStatus.ARCHIVED);
        long totalTasks = taskRepository.count();

        AdminAiKillSwitchResponse killSwitch = getKillSwitchStatus();

        long aiRequests30d = aiUsageLogRepository.countByCreatedAtGreaterThanEqual(thirtyDaysAgo);
        long aiErrors30d = aiUsageLogRepository.countByCreatedAtGreaterThanEqualAndStatusIn(
                thirtyDaysAgo, ERROR_OR_FALLBACK_STATUSES
        );

        long aiTokens30d = 0L;
        BigDecimal aiCost30d = BigDecimal.ZERO;
        List<Object[]> sums = aiUsageLogRepository.sumTokensAndCostSince(thirtyDaysAgo);
        if (sums != null && !sums.isEmpty()) {
            Object[] row = sums.get(0);
            aiTokens30d = toLong(row[0]);
            if (row[1] instanceof BigDecimal bd) {
                aiCost30d = bd;
            } else if (row[1] != null) {
                aiCost30d = new BigDecimal(row[1].toString());
            }
        }

        return new AdminOverviewResponse(
                totalUsers,
                activeUsers,
                suspendedUsers,
                dau,
                mau,
                totalProjects,
                activeProjects,
                archivedProjects,
                totalTasks,
                killSwitch.enabled(),
                killSwitch.reason(),
                aiTokens30d,
                aiCost30d,
                aiRequests30d,
                aiErrors30d
        );
    }

    @Transactional(readOnly = true)
    public AdminAiKillSwitchResponse getKillSwitchStatus() {
        SystemSetting setting = systemSettingRepository
                .findById(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY)
                .orElse(null);
        boolean enabled = extractEnabled(setting);
        String reason = extractReason(setting);
        return new AdminAiKillSwitchResponse(
                enabled,
                reason,
                setting != null ? setting.getUpdatedAt() : null,
                setting != null ? setting.getUpdatedBy() : null
        );
    }

    @Transactional
    public AdminAiKillSwitchResponse updateKillSwitch(
            UUID actorUserId,
            UpdateKillSwitchRequest request,
            String ipAddress
    ) {
        String cleanReason = request.reason() != null ? request.reason().trim() : "";
        SystemSetting setting = systemSettingRepository
                .findById(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY)
                .orElseGet(() -> {
                    SystemSetting created = new SystemSetting();
                    created.setSettingKey(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY);
                    return created;
                });

        setting.setSettingValue(Map.of(
                "enabled", request.enabled(),
                "reason", cleanReason
        ));
        setting.setUpdatedBy(actorUserId);
        setting.setUpdatedAt(clock.instant());
        SystemSetting saved = systemSettingRepository.save(setting);

        securityAuditService.record(
                actorUserId,
                "GLOBAL_AI_KILL_SWITCH_UPDATED",
                "SYSTEM_SETTING",
                SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY,
                Map.of("enabled", request.enabled(), "reason", cleanReason),
                ipAddress
        );
        return new AdminAiKillSwitchResponse(
                request.enabled(),
                cleanReason,
                saved.getUpdatedAt(),
                saved.getUpdatedBy()
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminAiUsageLogResponse> listAiLogs(
            UUID projectId,
            AiUsageStatus status,
            AiFeature feature,
            Instant from,
            Instant to,
            int page,
            int size
    ) {
        PageRequest pageable = PageRequest.of(
                Math.max(0, page),
                clampPageSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        Specification<AiUsageLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (projectId != null) {
                predicates.add(cb.equal(root.get("projectId"), projectId));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (feature != null) {
                predicates.add(cb.equal(root.get("feature"), feature));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<AiUsageLog> result = aiUsageLogRepository.findAll(spec, pageable);
        List<AiUsageLog> rows = result.getContent();

        Map<UUID, String> projectNames = resolveProjectNames(rows.stream()
                .map(AiUsageLog::getProjectId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<UUID, String> usernames = resolveUsernames(rows.stream()
                .map(AiUsageLog::getUserId).filter(Objects::nonNull).collect(Collectors.toSet()));

        return PageResponse.from(result, log -> new AdminAiUsageLogResponse(
                log.getId(),
                log.getProjectId(),
                log.getProjectId() != null ? projectNames.getOrDefault(log.getProjectId(), "Deleted Project") : "System",
                log.getUserId(),
                log.getUserId() != null ? usernames.getOrDefault(log.getUserId(), "unknown") : "system",
                log.getFeature(),
                log.getModel(),
                log.getPromptTokens(),
                log.getCompletionTokens(),
                log.getEstimatedCostUsd(),
                log.getLatencyMs(),
                log.getStatus(),
                log.getErrorCode(),
                log.getCreatedAt()
        ));
    }

    @Transactional(readOnly = true)
    public AdminAiSummaryResponse getAiSummary(Instant from, Instant to) {
        Instant effectiveTo = to != null ? to : clock.instant();
        Instant effectiveFrom = from != null ? from : effectiveTo.minus(Duration.ofDays(30));

        List<AiUsageLog> logs = aiUsageLogRepository
                .findByCreatedAtGreaterThanEqualAndCreatedAtLessThanEqualOrderByCreatedAtDesc(effectiveFrom, effectiveTo);

        long totalRequests = logs.size();
        long totalTokens = 0L;
        BigDecimal totalCost = BigDecimal.ZERO;
        long errorCount = 0L;

        Map<LocalDate, long[]> dailyCounters = new LinkedHashMap<>();
        Map<LocalDate, BigDecimal> dailyCosts = new LinkedHashMap<>();
        Map<UUID, long[]> projectCounters = new LinkedHashMap<>();
        Map<UUID, BigDecimal> projectCosts = new LinkedHashMap<>();

        for (AiUsageLog entry : logs) {
            long tokens = (long) entry.getPromptTokens() + entry.getCompletionTokens();
            BigDecimal cost = entry.getEstimatedCostUsd() != null ? entry.getEstimatedCostUsd() : BigDecimal.ZERO;
            boolean isErr = ERROR_OR_FALLBACK_STATUSES.contains(entry.getStatus());

            totalTokens += tokens;
            totalCost = totalCost.add(cost);
            if (isErr) {
                errorCount++;
            }

            if (entry.getCreatedAt() != null) {
                LocalDate day = LocalDate.ofInstant(entry.getCreatedAt(), ZoneOffset.UTC);
                long[] dc = dailyCounters.computeIfAbsent(day, d -> new long[3]);
                dc[0] += 1L;
                dc[1] += tokens;
                if (isErr) dc[2] += 1L;
                dailyCosts.merge(day, cost, BigDecimal::add);
            }

            if (entry.getProjectId() != null) {
                long[] pc = projectCounters.computeIfAbsent(entry.getProjectId(), id -> new long[3]);
                pc[0] += 1L;
                pc[1] += tokens;
                if (isErr) pc[2] += 1L;
                projectCosts.merge(entry.getProjectId(), cost, BigDecimal::add);
            }
        }

        double errorRate = totalRequests > 0 ? Math.round((errorCount * 10000.0) / totalRequests) / 100.0 : 0.0;

        List<DailyAiStat> dailyStats = dailyCounters.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new DailyAiStat(
                        e.getKey(),
                        e.getValue()[0],
                        e.getValue()[1],
                        dailyCosts.getOrDefault(e.getKey(), BigDecimal.ZERO),
                        e.getValue()[2]
                ))
                .toList();

        Map<UUID, String> projectNames = resolveProjectNames(projectCounters.keySet());
        List<ProjectAiStat> topProjects = projectCounters.entrySet().stream()
                .map(e -> new ProjectAiStat(
                        e.getKey(),
                        projectNames.getOrDefault(e.getKey(), "Deleted Project"),
                        e.getValue()[0],
                        e.getValue()[1],
                        projectCosts.getOrDefault(e.getKey(), BigDecimal.ZERO),
                        e.getValue()[2]
                ))
                .sorted(Comparator.comparingLong(ProjectAiStat::tokens).reversed())
                .limit(10)
                .toList();

        return new AdminAiSummaryResponse(
                totalRequests,
                totalTokens,
                totalCost,
                errorCount,
                errorRate,
                dailyStats,
                topProjects
        );
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminUserResponse> listUsers(
            String queryText,
            UserStatus status,
            SystemRole systemRole,
            int page,
            int size
    ) {
        PageRequest pageable = PageRequest.of(
                Math.max(0, page),
                clampPageSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (queryText != null && !queryText.isBlank()) {
                String clean = queryText.trim().toLowerCase(Locale.ROOT);
                if (clean.startsWith("@")) {
                    clean = clean.substring(1);
                }
                String likePattern = "%" + clean + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("username")), likePattern),
                        cb.like(cb.lower(root.get("email")), likePattern),
                        cb.like(cb.lower(root.get("fullName")), likePattern)
                ));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (systemRole != null) {
                predicates.add(cb.equal(root.get("systemRole"), systemRole));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<User> result = userRepository.findAll(spec, pageable);
        return PageResponse.from(result, AdminUserResponse::from);
    }

    @Transactional
    public AdminUserResponse updateUserStatus(
            UUID actorUserId,
            UUID targetUserId,
            UpdateUserStatusRequest request,
            String ipAddress
    ) {
        if (actorUserId.equals(targetUserId)) {
            throw new BadRequestException(
                    "CANNOT_MODIFY_OWN_ADMIN_ACCOUNT",
                    "Administrators cannot suspend or lock their own account"
            );
        }

        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        UserStatus previousStatus = target.getStatus();
        target.setStatus(request.status());
        if (request.status() == UserStatus.ACTIVE) {
            target.setFailedLoginAttempts(0);
            target.setLockedUntil(null);
        }
        User saved = userRepository.save(target);

        if (request.status() == UserStatus.SUSPENDED) {
            refreshTokenService.revokeAllForUser(target.getId(), "ADMIN_SUSPENDED");
        }

        String action = request.status() == UserStatus.SUSPENDED ? "USER_SUSPENDED" : "USER_ACTIVATED";
        String reason = request.reason() != null ? request.reason().trim() : "";
        securityAuditService.record(
                actorUserId,
                action,
                "USER",
                target.getId().toString(),
                Map.of(
                        "username", target.getUsername(),
                        "previousStatus", previousStatus.name(),
                        "newStatus", request.status().name(),
                        "reason", reason
                ),
                ipAddress
        );
        return AdminUserResponse.from(saved);
    }

    @Transactional
    public AdminUserResponse updateUserRole(
            UUID actorUserId,
            UUID targetUserId,
            UpdateUserRoleRequest request,
            String ipAddress
    ) {
        if (actorUserId.equals(targetUserId) && request.systemRole() != SystemRole.SYSTEM_ADMIN) {
            throw new BadRequestException(
                    "CANNOT_MODIFY_OWN_ADMIN_ACCOUNT",
                    "Administrators cannot revoke their own SYSTEM_ADMIN role"
            );
        }

        User target = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "User not found"));

        SystemRole previousRole = target.getSystemRole();
        target.setSystemRole(request.systemRole());
        User saved = userRepository.save(target);

        if (previousRole == SystemRole.SYSTEM_ADMIN && request.systemRole() != SystemRole.SYSTEM_ADMIN) {
            refreshTokenService.revokeAllForUser(target.getId(), "SYSTEM_ROLE_REVOKED");
        }

        String action = request.systemRole() == SystemRole.SYSTEM_ADMIN
                ? "SYSTEM_ADMIN_GRANTED"
                : "SYSTEM_ADMIN_REVOKED";
        securityAuditService.record(
                actorUserId,
                action,
                "USER",
                target.getId().toString(),
                Map.of(
                        "username", target.getUsername(),
                        "previousRole", previousRole.name(),
                        "newRole", request.systemRole().name()
                ),
                ipAddress
        );
        return AdminUserResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminProjectMetadataResponse> listProjectsMetadata(
            String queryText,
            ProjectStatus status,
            int page,
            int size
    ) {
        PageRequest pageable = PageRequest.of(
                Math.max(0, page),
                clampPageSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        Specification<Project> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (queryText != null && !queryText.isBlank()) {
                String likePattern = "%" + queryText.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), likePattern),
                        cb.like(cb.lower(root.get("keyPrefix")), likePattern)
                ));
            }
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<Project> result = projectRepository.findAll(spec, pageable);
        List<Project> projects = result.getContent();
        if (projects.isEmpty()) {
            return PageResponse.from(result, p -> toProjectMetadata(p, Map.of(), Map.of(), Map.of(), Map.of()));
        }

        List<UUID> projectIds = projects.stream().map(Project::getId).toList();
        Set<UUID> ownerIds = projects.stream().map(Project::getOwnerId).collect(Collectors.toSet());
        Map<UUID, String> ownerUsernames = resolveUsernames(ownerIds);
        Map<UUID, Long> memberCounts = toCountMap(projectMemberRepository.countMembersByProjectIds(projectIds));
        Map<UUID, Long> taskCounts = toCountMap(taskRepository.countTasksByProjectIds(projectIds));
        Instant monthStart = currentMonthStartUtc();
        Map<UUID, Long> monthlyTokens = toCountMap(aiUsageLogRepository.sumTokensByProjectIdsSince(projectIds, monthStart));

        return PageResponse.from(result, p -> toProjectMetadata(p, ownerUsernames, memberCounts, taskCounts, monthlyTokens));
    }

    @Transactional
    public AdminProjectMetadataResponse updateProjectAiConfig(
            UUID actorUserId,
            UUID projectId,
            UpdateProjectAiConfigRequest request,
            String ipAddress
    ) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));

        if (request.aiEnabled() != null) {
            project.setAiEnabled(request.aiEnabled());
        }
        if (request.allowMemberAi() != null) {
            project.setAllowMemberAi(request.allowMemberAi());
        }
        if (request.aiMonthlyQuota() != null) {
            project.setAiMonthlyQuota(request.aiMonthlyQuota());
        }

        Project saved = projectRepository.save(project);
        securityAuditService.record(
                actorUserId,
                "PROJECT_AI_CONFIG_UPDATED",
                "PROJECT",
                projectId.toString(),
                Map.of(
                        "keyPrefix", saved.getKeyPrefix(),
                        "aiEnabled", saved.isAiEnabled(),
                        "allowMemberAi", saved.isAllowMemberAi(),
                        "aiMonthlyQuota", saved.getAiMonthlyQuota()
                ),
                ipAddress
        );
        return buildSingleProjectMetadata(saved);
    }

    @Transactional
    public AdminProjectMetadataResponse setProjectStatus(
            UUID actorUserId,
            UUID projectId,
            ProjectStatus nextStatus,
            String ipAddress
    ) {
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("PROJECT_NOT_FOUND", "Project not found"));

        project.setStatus(nextStatus);
        Project saved = projectRepository.save(project);

        String auditAction = nextStatus == ProjectStatus.ARCHIVED
                ? "PROJECT_ARCHIVED_BY_ADMIN"
                : "PROJECT_RESTORED_BY_ADMIN";
        securityAuditService.record(
                actorUserId,
                auditAction,
                "PROJECT",
                projectId.toString(),
                Map.of("keyPrefix", saved.getKeyPrefix(), "name", saved.getName()),
                ipAddress
        );
        return buildSingleProjectMetadata(saved);
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminAuditLogResponse> listAuditLogs(
            String action,
            UUID actorUserId,
            Instant from,
            Instant to,
            int page,
            int size
    ) {
        PageRequest pageable = PageRequest.of(
                Math.max(0, page),
                clampPageSize(size),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );
        Specification<SecurityAuditLog> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (action != null && !action.isBlank()) {
                predicates.add(cb.like(
                        cb.upper(root.get("action")),
                        "%" + action.trim().toUpperCase(Locale.ROOT) + "%"
                ));
            }
            if (actorUserId != null) {
                predicates.add(cb.equal(root.get("actorUserId"), actorUserId));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<SecurityAuditLog> result = securityAuditLogRepository.findAll(spec, pageable);
        Set<UUID> actorIds = result.getContent().stream()
                .map(SecurityAuditLog::getActorUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<UUID, String> usernames = resolveUsernames(actorIds);

        return PageResponse.from(result, entry -> new AdminAuditLogResponse(
                entry.getId(),
                entry.getActorUserId(),
                entry.getActorUserId() != null ? usernames.getOrDefault(entry.getActorUserId(), "unknown") : "system",
                entry.getAction(),
                entry.getTargetType(),
                entry.getTargetId(),
                entry.getMetadataJson(),
                entry.getIpAddress(),
                entry.getCreatedAt()
        ));
    }

    private AdminProjectMetadataResponse buildSingleProjectMetadata(Project project) {
        List<UUID> ids = List.of(project.getId());
        Map<UUID, String> owners = resolveUsernames(Set.of(project.getOwnerId()));
        Map<UUID, Long> members = toCountMap(projectMemberRepository.countMembersByProjectIds(ids));
        Map<UUID, Long> tasks = toCountMap(taskRepository.countTasksByProjectIds(ids));
        Map<UUID, Long> tokens = toCountMap(
                aiUsageLogRepository.sumTokensByProjectIdsSince(ids, currentMonthStartUtc())
        );
        return toProjectMetadata(project, owners, members, tasks, tokens);
    }

    private AdminProjectMetadataResponse toProjectMetadata(
            Project project,
            Map<UUID, String> ownerUsernames,
            Map<UUID, Long> memberCounts,
            Map<UUID, Long> taskCounts,
            Map<UUID, Long> monthlyTokens
    ) {
        return new AdminProjectMetadataResponse(
                project.getId(),
                project.getKeyPrefix(),
                project.getName(),
                project.getOwnerId(),
                ownerUsernames.getOrDefault(project.getOwnerId(), "unknown"),
                project.getStatus(),
                project.isAiEnabled(),
                project.isAllowMemberAi(),
                project.getAiMonthlyQuota(),
                monthlyTokens.getOrDefault(project.getId(), 0L),
                memberCounts.getOrDefault(project.getId(), 0L),
                taskCounts.getOrDefault(project.getId(), 0L),
                project.getCreatedAt(),
                project.getUpdatedAt()
        );
    }

    private Map<UUID, String> resolveUsernames(Collection<UUID> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Map.of();
        }
        return userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getUsername));
    }

    private Map<UUID, String> resolveProjectNames(Collection<UUID> projectIds) {
        if (projectIds == null || projectIds.isEmpty()) {
            return Map.of();
        }
        return projectRepository.findAllById(projectIds).stream()
                .collect(Collectors.toMap(Project::getId, Project::getName));
    }

    private Instant currentMonthStartUtc() {
        return LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)
                .withDayOfMonth(1)
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant();
    }

    private static Map<UUID, Long> toCountMap(List<Object[]> rows) {
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            if (row[0] instanceof UUID id) {
                map.put(id, toLong(row[1]));
            }
        }
        return map;
    }

    private static long toLong(Object val) {
        return (val instanceof Number num) ? num.longValue() : 0L;
    }

    private static int clampPageSize(int size) {
        return Math.min(MAX_PAGE_SIZE, Math.max(1, size));
    }

    private static boolean extractEnabled(SystemSetting setting) {
        if (setting == null || setting.getSettingValue() == null) {
            return false;
        }
        Object val = setting.getSettingValue().get("enabled");
        if (val instanceof Boolean b) {
            return b;
        }
        return val != null && Boolean.parseBoolean(String.valueOf(val));
    }

    private static String extractReason(SystemSetting setting) {
        if (setting == null || setting.getSettingValue() == null) {
            return "";
        }
        Object val = setting.getSettingValue().get("reason");
        return val != null ? String.valueOf(val).trim() : "";
    }
}
