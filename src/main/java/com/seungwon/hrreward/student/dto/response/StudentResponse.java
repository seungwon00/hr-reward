package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.Grade;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.StudentStatus;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 학생 한 명 — 원장·실장 전용 응답 (MANAGER 이상인 StudentController만 쓴다).
 * 생년월일·만 나이는 이 응답에만 있고, 강사·태블릿이 받는 응답에는 넣지 않는다 (설계 academy.md 15.2).
 * PIN 원문은 들어 있지 않다 (발급·재발급 응답에서만 한 번 보여 준다)
 * @param age 오늘(서버 Asia/Seoul) 기준 만 나이. 생년월일이 없으면 null
 * @param group 소속 반. 없으면 null
 * @param classes 지금 수강 중인 반
 */
public record StudentResponse(Long studentId, String name, Grade grade, LocalDate birthDate, Integer age,
                              GroupRef group, StudentStatus status, LocalDateTime pinIssuedAt,
                              LocalDateTime leftAt, LocalDate purgeAfter, List<ClassRef> classes) {

    public static StudentResponse of(Student student, List<ClassRef> classes, LocalDate today) {
        return new StudentResponse(student.getId(), student.getName(), student.getGrade(), student.getBirthDate(),
                student.ageOn(today), GroupRef.from(student.getGroup()), student.getStatus(),
                student.getPinIssuedAt(), student.getLeftAt(), student.getPurgeAfter(), classes);
    }
}
