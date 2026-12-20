package com.seungwon.hrreward.student.domain;

import java.util.List;

/**
 * 오늘 출석 보드의 한 칸: 그날 수업 회차와 그 반을 수강 중인 학생들
 */
public record SessionRoster(PlannedSession session, Long teacherMemberId, String teacherName,
                           List<RosterStudent> students) {

    /** 강사도 받는 값이라 생년월일은 넣지 않는다 (소속 반은 이름만) */
    public record RosterStudent(Long studentId, String name, Grade grade, Long groupId, String groupName) {

        public static RosterStudent of(Student student) {
            StudentGroup group = student.getGroup();
            return new RosterStudent(student.getId(), student.getName(), student.getGrade(),
                    group == null ? null : group.getId(), group == null ? null : group.getName());
        }
    }
}
