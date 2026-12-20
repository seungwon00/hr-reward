package com.seungwon.hrreward.student.domain;

/**
 * 보호자 동의서 문안 버전. 문안(웹 동의서 인쇄 화면)을 바꾸면 이 값을 올린다.
 * 동의 기록(student_consents.consent_version)에 그때의 버전이 남는다.
 * v2: 수집 항목에 생년월일(선택), 이용 목적에 나이 확인·보호자 동의 필요 여부 확인 (설계 academy.md 15.2)
 */
public final class ConsentForm {

    public static final String CURRENT_VERSION = "2026-12-v2";

    private ConsentForm() {
    }
}
