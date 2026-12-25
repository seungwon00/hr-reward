package com.seungwon.hrreward.student.dto.response;

/**
 * 원장 화면 "파기 대기": 보관 기간이 끝났지만 파기 배치가 아직 지우지 않은 학생 수.
 * 이미 파기된 것으로 보므로 이름은 주지 않는다
 */
public record PurgePendingResponse(long count) {
}
