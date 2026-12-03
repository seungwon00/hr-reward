package com.seungwon.hrreward.coupon.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 수동 지급(칭찬): 한 종류의 쿠폰을 여러 명에게 같은 사유로, 1인당 quantity장(생략하면 1장).
 * 1장 = 1회 사용이라 수량만큼 쿠폰을 따로 발급한다. 총 장수(인원 × quantity) 상한은 서비스에서 확인한다
 */
public record CouponIssueRequest(
        @NotNull
        Long templateId,
        @NotEmpty @Size(max = 50)
        List<@NotNull Long> memberIds,
        @NotBlank @Size(max = 100)
        String reason,
        @Min(1) @Max(10)
        Integer quantity
) {

    public int quantityOrDefault() {
        return quantity != null ? quantity : 1;
    }
}
