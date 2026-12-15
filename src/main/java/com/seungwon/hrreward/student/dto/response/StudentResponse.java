package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.Grade;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.StudentStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 학생 한 명. PIN 원문은 들어 있지 않다 (발급·재발급 응답에서만 한 번 보여 준다)
 * @param classes 지금 수강 중인 반
 */
public record StudentResponse(Long studentId, String name, Grade grade, StudentStatus status,
                              LocalDateTime pinIssuedAt, LocalDateTime leftAt, LocalDate purgeAfter,
                              List<ClassRef> classes) {

    public static StudentResponse of(Student student, List<ClassRef> classes) {
        return new StudentResponse(student.getId(), student.getName(), student.getGrade(), student.getStatus(),
                student.getPinIssuedAt(), student.getLeftAt(), student.getPurgeAfter(), classes);
    }
}
