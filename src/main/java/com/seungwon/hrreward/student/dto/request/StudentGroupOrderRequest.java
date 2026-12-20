package com.seungwon.hrreward.student.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

// 열린 소속 반 전체의 새 순서 (앞에서부터)
public record StudentGroupOrderRequest(
        @NotNull @Size(max = 100)
        List<@NotNull Long> groupIds
) {
}
