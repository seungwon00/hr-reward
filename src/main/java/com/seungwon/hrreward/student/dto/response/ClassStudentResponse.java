package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.ClassEnrollment;
import com.seungwon.hrreward.student.domain.Grade;

import java.time.LocalDate;

// 반에 수강 중인 학생 (강사 화면에도 쓰므로 이름·학년·수강 시작일만)
public record ClassStudentResponse(Long studentId, String name, Grade grade, LocalDate startDate) {

    public static ClassStudentResponse from(ClassEnrollment enrollment) {
        return new ClassStudentResponse(enrollment.getStudent().getId(), enrollment.getStudent().getName(),
                enrollment.getStudent().getGrade(), enrollment.getStartDate());
    }
}
