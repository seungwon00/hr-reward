package com.seungwon.hrreward.studentattendance.dto.response;

import com.seungwon.hrreward.student.domain.Grade;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * 오늘 출석 보드: 그날 수업 회차(시작 시각 순)와 반 학생별 판정. 강사는 담당 반만 받는다
 */
public record TodayBoardResponse(LocalDate date, List<BoardSession> sessions) {

    public record BoardSession(Long scheduleId, Long classId, String className, String teacherName,
                               LocalTime startTime, LocalTime endTime, List<BoardStudent> students) {
    }

    public record BoardStudent(Long studentId, String name, Grade grade, SessionAttendance attendance) {
    }
}
