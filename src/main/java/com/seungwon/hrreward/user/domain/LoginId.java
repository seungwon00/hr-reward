package com.seungwon.hrreward.user.domain;

import java.util.Locale;

/**
 * 학생 계정 로그인 ID 규칙: 영소문자·숫자 4~20자 (@가 없어 이메일과 겹치지 않는다).
 * DB CHECK(ck_users_login_id_format, V26)와 같은 규칙이다. 입력은 trim·소문자로 맞춘 뒤 검사한다
 */
public final class LoginId {

    public static final String PATTERN = "^[a-z0-9]{4,20}$";
    public static final String MESSAGE = "로그인 ID는 영문 소문자와 숫자 4~20자로 입력해 주세요.";

    private LoginId() {
    }

    /** null은 그대로 (필수 여부는 @NotBlank가 본다) */
    public static String normalize(String input) {
        return input == null ? null : input.trim().toLowerCase(Locale.ROOT);
    }
}
