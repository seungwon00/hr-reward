package com.seungwon.hrreward.studentaccount.dto.response;

// 학생 본인 가입 결과. 이어서 이 로그인 ID로 로그인한다
public record StudentAccountSignupResponse(Long userId, String loginId) {
}
