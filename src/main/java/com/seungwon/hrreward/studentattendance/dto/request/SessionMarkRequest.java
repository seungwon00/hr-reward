package com.seungwon.hrreward.studentattendance.dto.request;

import com.seungwon.hrreward.studentattendance.domain.SessionMarkType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** 회차(시간표 행 × 날짜) 하나를 사유 결석·출석 인정으로 표시. 이미 있으면 바꾼다 */
public record SessionMarkRequest(@NotNull Long studentId, @NotNull Long scheduleId, @NotNull LocalDate date,
                                 @NotNull SessionMarkType type, @Size(max = 100) String memo) {
}
