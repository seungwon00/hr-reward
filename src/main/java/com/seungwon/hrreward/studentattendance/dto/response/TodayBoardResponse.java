package com.seungwon.hrreward.studentattendance.dto.response;

import com.seungwon.hrreward.student.domain.Grade;
import com.seungwon.hrreward.studentattendance.domain.DayPresence;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * 오늘 출석 보드: 그날 수업 회차(시작 시각 순)와 반 학생별 판정. 강사는 담당 반만 받는다.
 * presence는 수업과 상관없는 그날 방문 기준 지금 상태(학원에 있음·하원함·아직 안 옴), attendance는 그 수업의 판정.
 * 강사도 받는 응답이라 생년월일·만 나이는 넣지 않는다 (소속 반은 이름만, 설계 academy.md 15.2)
 */
public record TodayBoardResponse(LocalDate date, List<BoardSession> sessions) {

    public record BoardSession(Long scheduleId, Long classId, String className, String teacherName,
                               LocalTime startTime, LocalTime endTime, List<BoardStudent> students) {
    }

    public record BoardStudent(Long studentId, String name, Grade grade, Long groupId, String groupName,
                               DayPresence presence, SessionAttendance attendance) {
    }
}
