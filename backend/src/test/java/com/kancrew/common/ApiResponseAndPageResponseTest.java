package com.kancrew.common;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseAndPageResponseTest {

    @Test
    void okWrapsDataWithoutError() {
        ApiResponse<String> response = ApiResponse.ok("hello");

        assertThat(response.success()).isTrue();
        assertThat(response.data()).isEqualTo("hello");
        assertThat(response.message()).isNull();
        assertThat(response.error()).isNull();
        assertThat(response.timestamp()).isNotNull();
    }

    @Test
    void okWithMessageSetsDataAndMessage() {
        ApiResponse<Integer> response = ApiResponse.ok(42, "Created successfully");

        assertThat(response.success()).isTrue();
        assertThat(response.data()).isEqualTo(42);
        assertThat(response.message()).isEqualTo("Created successfully");
        assertThat(response.error()).isNull();
    }

    @Test
    void errorWrapsApiErrorAndMarksUnsuccessful() {
        ApiError error = ApiError.of(
                "VALIDATION_ERROR",
                "Validation failed",
                List.of(new FieldErrorDetail("email", "Invalid email", "Email")),
                "trace-123"
        );

        ApiResponse<Void> response = ApiResponse.error(error);

        assertThat(response.success()).isFalse();
        assertThat(response.data()).isNull();
        assertThat(response.error()).isNotNull();
        assertThat(response.error().code()).isEqualTo("VALIDATION_ERROR");
        assertThat(response.error().traceId()).isEqualTo("trace-123");
        assertThat(response.error().fieldErrors()).hasSize(1);
    }

    @Test
    void pageResponseMapsSpringPageAndSupportsMapper() {
        Page<Integer> page = new PageImpl<>(List.of(10, 20), PageRequest.of(1, 2), 5);

        PageResponse<Integer> direct = PageResponse.from(page);
        assertThat(direct.content()).containsExactly(10, 20);
        assertThat(direct.page()).isEqualTo(1);
        assertThat(direct.size()).isEqualTo(2);
        assertThat(direct.totalElements()).isEqualTo(5);
        assertThat(direct.totalPages()).isEqualTo(3);
        assertThat(direct.first()).isFalse();
        assertThat(direct.last()).isFalse();
        assertThat(direct.hasNext()).isTrue();
        assertThat(direct.hasPrevious()).isTrue();

        PageResponse<String> mapped = PageResponse.from(page, val -> "item-" + val);
        assertThat(mapped.content()).containsExactly("item-10", "item-20");
        assertThat(mapped.totalElements()).isEqualTo(5);
    }
}
