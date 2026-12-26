package com.kancrew.config;

import com.kancrew.admin.SecurityAuditService;
import com.kancrew.admin.SystemSetting;
import com.kancrew.admin.SystemSettingRepository;
import com.kancrew.auth.SystemRole;
import com.kancrew.auth.User;
import com.kancrew.auth.UserRepository;
import com.kancrew.board.TaskRepository;
import com.kancrew.common.GlobalExceptionHandler;
import com.kancrew.common.HealthController;
import com.kancrew.common.TraceIdFilter;
import com.kancrew.project.ProjectMemberRepository;
import com.kancrew.project.ProjectRepository;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import com.kancrew.security.ProjectAccessGuard;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = HealthController.class)
@Import({
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        ProjectAccessGuard.class,
        GlobalExceptionHandler.class,
        TraceIdFilter.class
})
class ObservabilityAndActuatorSecurityTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;

    @MockitoBean private ProjectMemberRepository projectMemberRepository;
    @MockitoBean private SecurityAuditService securityAuditService;

    @Test
    void registersDomainMetricsSafelyAndProtectsActuatorMetricsFromNonAdmins() throws Exception {
        UserRepository userRepo = mock(UserRepository.class);
        ProjectRepository projectRepo = mock(ProjectRepository.class);
        TaskRepository taskRepo = mock(TaskRepository.class);
        SystemSettingRepository settingRepo = mock(SystemSettingRepository.class);

        when(userRepo.count()).thenReturn(15L);
        when(projectRepo.count()).thenReturn(4L);
        when(taskRepo.count()).thenReturn(62L);

        SystemSetting ks = new SystemSetting();
        ks.setSettingKey(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY);
        ks.setSettingValue(Map.of("enabled", true));
        when(settingRepo.findById(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY)).thenReturn(Optional.of(ks));

        KancrewObservabilityConfig config = new KancrewObservabilityConfig();
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        config.kancrewDomainMetricsBinder(userRepo, projectRepo, taskRepo, settingRepo).bindTo(registry);

        assertThat(registry.get("kancrew.users.total").gauge().value()).isEqualTo(15.0);
        assertThat(registry.get("kancrew.projects.total").gauge().value()).isEqualTo(4.0);
        assertThat(registry.get("kancrew.tasks.total").gauge().value()).isEqualTo(62.0);
        assertThat(registry.get("kancrew.ai.kill_switch.active").gauge().value()).isEqualTo(1.0);

        HealthIndicator aiHealth = config.kancrewAiPolicyHealthIndicator(settingRepo);
        Health health = aiHealth.health();
        assertThat(health.getStatus()).isEqualTo(Status.UP);
        assertThat(health.getDetails().get("aiKillSwitch")).isEqualTo("ENABLED");

        // Public health endpoint works without auth
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("UP"));

        // Non-admin user cannot access protected actuator metrics endpoints -> 403 Forbidden
        User standardUser = new User();
        standardUser.setId(UUID.randomUUID());
        standardUser.setUsername("dinhthanh");
        standardUser.setEmail("thanh@kancrew.vn");
        standardUser.setSystemRole(SystemRole.STANDARD_USER);
        String userToken = "Bearer " + jwtService.issueAccessToken(standardUser);

        mockMvc.perform(get("/actuator/metrics"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/metrics")
                        .header(HttpHeaders.AUTHORIZATION, userToken))
                .andExpect(status().isForbidden());
    }
}
