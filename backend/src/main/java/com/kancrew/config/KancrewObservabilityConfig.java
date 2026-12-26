package com.kancrew.config;

import com.kancrew.admin.SystemSetting;
import com.kancrew.admin.SystemSettingRepository;
import com.kancrew.auth.UserRepository;
import com.kancrew.board.TaskRepository;
import com.kancrew.project.ProjectRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.function.LongSupplier;

@Configuration
public class KancrewObservabilityConfig {

    @Bean
    @ConditionalOnBean({UserRepository.class, ProjectRepository.class, TaskRepository.class})
    public MeterBinder kancrewDomainMetricsBinder(
            UserRepository userRepository,
            ProjectRepository projectRepository,
            TaskRepository taskRepository,
            SystemSettingRepository systemSettingRepository
    ) {
        return registry -> {
            Gauge.builder("kancrew.users.total", () -> safeCount(userRepository::count))
                    .description("Total registered Kancrew users")
                    .register(registry);
            Gauge.builder("kancrew.projects.total", () -> safeCount(projectRepository::count))
                    .description("Total Kancrew projects")
                    .register(registry);
            Gauge.builder("kancrew.tasks.total", () -> safeCount(taskRepository::count))
                    .description("Total Kanban tasks across projects")
                    .register(registry);
            Gauge.builder("kancrew.ai.kill_switch.active", () -> isKillSwitchEnabled(systemSettingRepository) ? 1.0 : 0.0)
                    .description("1 if Global AI Kill-Switch is currently active, otherwise 0")
                    .register(registry);
        };
    }

    @Bean
    @ConditionalOnBean(SystemSettingRepository.class)
    public HealthIndicator kancrewAiPolicyHealthIndicator(SystemSettingRepository systemSettingRepository) {
        return () -> {
            boolean killSwitchActive = isKillSwitchEnabled(systemSettingRepository);
            return Health.up()
                    .withDetail("aiKillSwitch", killSwitchActive ? "ENABLED" : "DISABLED")
                    .build();
        };
    }

    private static long safeCount(LongSupplier supplier) {
        try {
            return supplier.getAsLong();
        } catch (RuntimeException ex) {
            return 0L;
        }
    }

    private static boolean isKillSwitchEnabled(SystemSettingRepository repository) {
        try {
            return repository.findById(SystemSetting.AI_GLOBAL_KILL_SWITCH_KEY)
                    .map(SystemSetting::getSettingValue)
                    .map(val -> val != null && Boolean.parseBoolean(String.valueOf(val.get("enabled"))))
                    .orElse(false);
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
