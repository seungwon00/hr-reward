package com.seungwon.hrreward.payroll.dto.response;

import com.seungwon.hrreward.payroll.domain.HourlyWage;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 시급 이력 한 행. memberId가 null이면 매장 기본, hourlyWage가 null이면 매장 기본을 따름(덮어쓰기 해제).
 * editable: 마감된 기간에 영향이 없어 바꾸거나 지울 수 있는지.
 * minimumWage: 적용 시작 연도의 최저임금(표에 없으면 null), belowMinimumWage: 그보다 낮은지 (경고만)
 */
public record HourlyWageResponse(Long wageId, Long memberId, BigDecimal hourlyWage, LocalDate effectiveFrom,
                                 String createdByName, LocalDateTime createdAt, boolean editable,
                                 BigDecimal minimumWage, boolean belowMinimumWage) {

    public static HourlyWageResponse of(HourlyWage wage, boolean editable, BigDecimal minimumWage) {
        boolean below = minimumWage != null && wage.getHourlyWage() != null
                && wage.getHourlyWage().compareTo(minimumWage) < 0;
        return new HourlyWageResponse(wage.getId(), wage.isStoreDefault() ? null : wage.getMember().getId(),
                wage.getHourlyWage(), wage.getEffectiveFrom(), wage.getCreatedBy().getName(), wage.getCreatedAt(),
                editable, minimumWage, below);
    }
}
