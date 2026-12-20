package com.seungwon.hrreward.student.dto.response;

import java.util.List;

/**
 * 학생 상세: 기본 정보 + 동의·철회 기록 (오래된 것부터)
 * @param birthDateConsented 가장 최근 동의가 생년월일을 수집 항목에 넣은 문안(v2 이상)으로 받은 것인가.
 *                           아니면 생년월일을 입력할 수 없고 새 동의서를 받아 다시 기록해야 한다 (설계 academy.md 15.2)
 */
public record StudentDetailResponse(StudentResponse student, List<ConsentResponse> consents, boolean birthDateConsented) {
}
