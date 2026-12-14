package com.seungwon.hrreward.payroll.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 시급 추가. memberId가 없으면 매장 기본 시급(금액 필수), 있으면 그 직원 덮어쓰기.
 * 직원 행에서 hourlyWage를 비우면 effectiveFrom부터 매장 기본을 따른다
 */
public record HourlyWageCreateRequest(
        Long memberId,
        @DecimalMin("1") @DecimalMax("1000000") @Digits(integer = 7, fraction = 0)
        BigDecimal hourlyWage,
        @NotNull
        LocalDate effectiveFrom
) {
}
