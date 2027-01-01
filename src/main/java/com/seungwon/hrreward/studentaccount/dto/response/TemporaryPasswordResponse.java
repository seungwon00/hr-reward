package com.seungwon.hrreward.studentaccount.dto.response;

// 원장·실장이 재설정한 학생 계정(SELF)의 임시 비밀번호. 이 응답에만 있고 저장·로그되지 않는다 (no-store)
public record TemporaryPasswordResponse(String temporaryPassword) {
}
