package com.seungwon.hrreward.user.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

// 로그인 ID 규칙 = DB CHECK(ck_users_login_id_format)와 같다. 입력은 trim·소문자로 맞춘 뒤 검사
class LoginIdTest {

    @Test
    void inputIsTrimmedAndLowercased() {
        assertThat(LoginId.normalize(" MinJun01 ")).isEqualTo("minjun01");
        assertThat(LoginId.normalize(null)).isNull();
    }

    @Test
    void ruleIsFourToTwentyLowercaseLettersOrDigits() {
        assertThat("kid01").matches(LoginId.PATTERN);
        assertThat("a".repeat(20)).matches(LoginId.PATTERN);
        assertThat("1234").matches(LoginId.PATTERN);

        assertThat("Kid01").doesNotMatch(LoginId.PATTERN);
        assertThat("ki@d1").doesNotMatch(LoginId.PATTERN);
        assertThat("abc").doesNotMatch(LoginId.PATTERN);
        assertThat("a".repeat(21)).doesNotMatch(LoginId.PATTERN);
        assertThat("kid_01").doesNotMatch(LoginId.PATTERN);
    }
}
