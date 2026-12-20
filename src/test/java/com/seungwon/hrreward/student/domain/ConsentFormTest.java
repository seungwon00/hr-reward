package com.seungwon.hrreward.student.domain;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConsentFormTest {

    @Test
    void onlyFormsFromV2OnCoverTheBirthDate() {
        assertThat(ConsentForm.CURRENT_VERSION).isEqualTo("2026-12-v2");
        assertThat(ConsentForm.coversBirthDate("2026-12-v1")).isFalse();
        assertThat(ConsentForm.coversBirthDate("2026-12-v2")).isTrue();
        // 모르는 버전은 포함하지 않는다고 본다
        assertThat(ConsentForm.coversBirthDate("2099-01-v9")).isFalse();
        assertThat(ConsentForm.coversBirthDate(null)).isFalse();
    }
}
