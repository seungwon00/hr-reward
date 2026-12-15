package com.seungwon.hrreward.student.dto.response;

import java.util.List;

// 학생 상세: 기본 정보 + 동의·철회 기록 (오래된 것부터)
public record StudentDetailResponse(StudentResponse student, List<ConsentResponse> consents) {
}
