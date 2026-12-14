package com.seungwon.hrreward.payroll.dto.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;

import java.math.BigDecimal;

// 시급 금액만 바꾼다 (대상·적용일은 그대로). 직원 행은 비우면 매장 기본을 따른다
public record HourlyWageUpdateRequest(
        @DecimalMin("1") @DecimalMax("1000000") @Digits(integer = 7, fraction = 0)
        BigDecimal hourlyWage
) {
}
