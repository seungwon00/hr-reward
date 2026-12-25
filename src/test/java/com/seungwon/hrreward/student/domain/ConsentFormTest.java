package com.seungwon.hrreward.student.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConsentFormTest {

    @Test
    void currentFormIsV3() {
        assertThat(ConsentForm.CURRENT_VERSION).isEqualTo("2026-12-v3");
    }

    @Test
    void onlyFormsFromV2OnCoverTheBirthDate() {
        assertThat(ConsentForm.coversBirthDate("2026-12-v1")).isFalse();
        assertThat(ConsentForm.coversBirthDate("2026-12-v2")).isTrue();
        assertThat(ConsentForm.coversBirthDate("2026-12-v3")).isTrue();
        // 모르는 버전은 포함하지 않는다고 본다 (문자열로는 v3보다 "뒤"인 값도)
        assertThat(ConsentForm.coversBirthDate("2099-01-v9")).isFalse();
        assertThat(ConsentForm.coversBirthDate("2026-12-v10")).isFalse();
        assertThat(ConsentForm.coversBirthDate(null)).isFalse();
    }
}
