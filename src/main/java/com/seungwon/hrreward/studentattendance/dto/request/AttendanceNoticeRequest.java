package com.seungwon.hrreward.studentattendance.dto.request;

import com.seungwon.hrreward.studentattendance.domain.AttendanceNoticeType;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/** 보호자 출석 연락: 종류 + 날짜 (사유 칸 없음) */
public record AttendanceNoticeRequest(@NotNull AttendanceNoticeType type, @NotNull LocalDate date) {
}
