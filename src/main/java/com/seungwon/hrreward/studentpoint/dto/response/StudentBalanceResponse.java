package com.seungwon.hrreward.studentpoint.dto.response;

import com.seungwon.hrreward.student.domain.Grade;

/** 포인트 화면 학생 목록 한 줄 */
public record StudentBalanceResponse(Long studentId, String name, Grade grade, int balance) {
}
