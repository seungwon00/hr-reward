package com.seungwon.hrreward.student.dto.request;

import jakarta.validation.constraints.NotNull;

public record EnrollmentRequest(@NotNull Long studentId) {
}
