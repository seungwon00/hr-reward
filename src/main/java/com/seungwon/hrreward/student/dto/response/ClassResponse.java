package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.AcademyClass;

import java.util.List;

/**
 * 반 한 개
 * @param schedules 오늘 이후에도 유효한 시간표 (지금 것 + 예정된 것)
 * @param students  지금 수강 중인 학생
 */
public record ClassResponse(Long classId, String name, boolean active, Long teacherMemberId, String teacherName,
                            List<ClassScheduleResponse> schedules, List<ClassStudentResponse> students) {

    public static ClassResponse of(AcademyClass academyClass, List<ClassScheduleResponse> schedules,
                                   List<ClassStudentResponse> students) {
        var teacher = academyClass.getTeacher();
        return new ClassResponse(academyClass.getId(), academyClass.getName(), academyClass.isActive(),
                teacher == null ? null : teacher.getId(), teacher == null ? null : teacher.getUser().getName(),
                schedules, students);
    }
}
