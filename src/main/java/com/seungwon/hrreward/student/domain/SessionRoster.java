package com.seungwon.hrreward.student.domain;

import java.util.List;

/**
 * 오늘 출석 보드의 한 칸: 그날 수업 회차와 그 반을 수강 중인 학생들
 */
public record SessionRoster(PlannedSession session, Long teacherMemberId, String teacherName,
                           List<RosterStudent> students) {

    public record RosterStudent(Long studentId, String name, Grade grade) {
    }
}
