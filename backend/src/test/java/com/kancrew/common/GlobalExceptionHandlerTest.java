package com.kancrew.common;

import com.kancrew.common.exception.ConflictException;
import com.kancrew.common.exception.ForbiddenException;
import com.kancrew.common.exception.ResourceNotFoundException;
import com.kancrew.common.exception.ServiceUnavailableException;
import com.kancrew.config.JwtProperties;
import com.kancrew.config.SecurityConfig;
import com.kancrew.security.JwtAuthFilter;
import com.kancrew.security.JwtService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {HealthController.class, GlobalExceptionHandlerTest.TestStubController.class})
@Import({
        GlobalExceptionHandler.class,
        TraceIdFilter.class,
        SecurityConfig.class,
        JwtService.class,
        JwtAuthFilter.class,
        GlobalExceptionHandlerTest.TestStubController.class
})
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @RestController
    @Validated
    @RequestMapping("/api/v1/test-errors")
    static class TestStubController {

        record SamplePayload(
                @NotBlank(message = "Name is required") String name,
                @NotBlank(message = "Password is required") String password
        ) {}

        @PostMapping("/validate")
        ApiResponse<String> validate(@Valid @RequestBody SamplePayload payload) {
            return ApiResponse.ok(payload.name());
        }

        @GetMapping("/param")
        ApiResponse<Integer> validateParam(@RequestParam @Min(1) int page) {
            return ApiResponse.ok(page);
        }

        @GetMapping("/uuid/{id}")
        ApiResponse<UUID> pathUuid(@PathVariable UUID id) {
            return ApiResponse.ok(id);
        }

        @GetMapping("/not-found")
        void notFound() {
            throw new ResourceNotFoundException("Project not found");
        }

        @GetMapping("/conflict")
        void conflict() {
            throw new ConflictException("LAST_OWNER_CONFLICT", "Cannot remove the last project owner");
        }

        @GetMapping("/forbidden")
        void forbidden() {
            throw new ForbiddenException("Project membership required");
        }

        @GetMapping("/spring-denied")
        void springDenied() {
            throw new AccessDeniedException("Secret role check internal detail");
        }

        @GetMapping("/ai-disabled")
        void aiDisabled() {
            throw new ServiceUnavailableException("AI_DISABLED", "AI features are temporarily disabled");
        }

        @GetMapping("/db-conflict")
        void dbConflict() {
            throw new DataIntegrityViolationException("ERROR: duplicate key value violates unique constraint \"users_email_key\"");
        }

        @GetMapping("/unexpected")
        void unexpected() {
            throw new IllegalStateException("jdbc:postgresql://prod-db:5432/kancrew password=supersecret");
        }
    }

    @Test
    void healthEndpointReturnsStandardApiResponse() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Trace-Id"))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("UP"))
                .andExpect(jsonPath("$.timestamp", notNullValue()));
    }

    @Test
    @WithMockUser
    void validationErrorsReturnFieldDetailsWithoutLeakingValues() throws Exception {
        mockMvc.perform(post("/api/v1/test-errors/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "", "password": "   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.traceId", notNullValue()))
                .andExpect(jsonPath("$.error.timestamp", notNullValue()))
                .andExpect(jsonPath("$.error.fieldErrors[*].field", hasItem("name")))
                .andExpect(jsonPath("$.error.fieldErrors[*].field", hasItem("password")));
    }

    @Test
    @WithMockUser
    void methodParamValidationReturnsFieldErrors() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/param").param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.fieldErrors[0].field").value("page"));
    }

    @Test
    @WithMockUser
    void malformedJsonDoesNotLeakJacksonInternals() throws Exception {
        mockMvc.perform(post("/api/v1/test-errors/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.error.message", not(containsString("jackson"))));
    }

    @Test
    @WithMockUser
    void typeMismatchDoesNotLeakJavaTypeNames() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/uuid/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.error.message", not(containsString("java.util.UUID"))));
    }

    @Test
    @WithMockUser
    void apiExceptionsMapToExpectedHttpStatuses() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/test-errors/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("LAST_OWNER_CONFLICT"));

        mockMvc.perform(get("/api/v1/test-errors/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/v1/test-errors/ai-disabled"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("AI_DISABLED"));
    }

    @Test
    @WithMockUser
    void springAccessDeniedReturnsGenericForbiddenMessage() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/spring-denied"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"))
                .andExpect(jsonPath("$.error.message", not(containsString("Secret role check"))));
    }

    @Test
    @WithMockUser
    void dataIntegrityViolationDoesNotLeakSqlConstraintNames() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/db-conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DATA_CONFLICT"))
                .andExpect(jsonPath("$.error.message", not(containsString("users_email_key"))));
    }

    @Test
    @WithMockUser
    void unexpectedExceptionNeverLeaksStacktraceOrSecrets() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/unexpected")
                        .header("X-Request-Id", "req-abc-123"))
                .andExpect(status().isInternalServerError())
                .andExpect(header().string("X-Trace-Id", "req-abc-123"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.error.traceId").value("req-abc-123"))
                .andExpect(jsonPath("$.error.message", not(containsString("supersecret"))))
                .andExpect(jsonPath("$.error.message", not(containsString("postgresql"))))
                .andExpect(jsonPath("$.stackTrace").doesNotExist());
    }

    @Test
    @WithMockUser
    void invalidIncomingRequestIdIsSanitized() throws Exception {
        mockMvc.perform(get("/api/v1/test-errors/not-found")
                        .header("X-Request-Id", "bad\nheader<script>"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.traceId", not(containsString("<script>"))));
    }
}
