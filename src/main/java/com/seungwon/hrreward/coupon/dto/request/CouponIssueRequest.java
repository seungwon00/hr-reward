package com.seungwon.hrreward.coupon.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

// 수동 지급(칭찬): 한 종류의 쿠폰을 여러 명에게 같은 사유로
public record CouponIssueRequest(
        @NotNull
        Long templateId,
        @NotEmpty @Size(max = 50)
        List<@NotNull Long> memberIds,
        @NotBlank @Size(max = 100)
        String reason
) {
}
