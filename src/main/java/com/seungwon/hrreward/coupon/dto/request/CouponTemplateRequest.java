package com.seungwon.hrreward.coupon.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

// 쿠폰 종류 만들기·수정. 매장 혜택(예: "음료 1잔 무료", "식사 1회 제공")만 다룬다
public record CouponTemplateRequest(
        @NotBlank @Size(max = 30)
        String name,
        @Size(max = 200)
        String description,
        // 발급일 포함 N일
        @NotNull @Min(1) @Max(365)
        Integer validDays,
        // 선택. CouponIcon 키. 만들 때 생략하면 기본 아이콘(null).
        // 수정 때는 생략(null)하면 그대로 두고, 빈 문자열이면 지운다 — 아이콘을 모르는 기존 화면이 지우지 않도록
        @Size(max = 30)
        String iconKey
) {
}
