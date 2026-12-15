package com.seungwon.hrreward.student.domain;

/**
 * 보호자 동의서 문안 버전. 문안(웹 동의서 인쇄 화면)을 바꾸면 이 값을 올린다.
 * 동의 기록(student_consents.consent_version)에 그때의 버전이 남는다
 */
public final class ConsentForm {

    public static final String CURRENT_VERSION = "2026-12-v1";

    private ConsentForm() {
    }
}
