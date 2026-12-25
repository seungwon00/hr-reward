package com.seungwon.hrreward.student.domain;

import java.util.List;

/**
 * 보호자 동의서 문안 버전. 문안(웹 동의서 인쇄 화면)을 바꾸면 이 값을 올린다.
 * 동의 기록(student_consents.consent_version)에 그때의 버전이 남는다.
 * v2: 수집 항목에 생년월일(선택), 이용 목적에 나이 확인·보호자 동의 필요 여부 확인 (설계 academy.md 15.2)
 * v3: 동의 철회 뒤 파기 시점(서면은 다음 날, 앱은 유예 뒤). 수집 항목·목적·보유 기간은 v2와 같다 (결정 24)
 */
public final class ConsentForm {

    /** 지금까지 쓴 문안 버전 (오래된 것부터). 새 버전은 끝에 더한다 */
    private static final List<String> VERSIONS = List.of("2026-12-v1", "2026-12-v2", "2026-12-v3");

    public static final String CURRENT_VERSION = VERSIONS.getLast();

    /** 생년월일을 수집 항목에 넣은 첫 버전 */
    public static final String BIRTH_DATE_SINCE = "2026-12-v2";

    private ConsentForm() {
    }

    /**
     * 이 문안으로 받은 동의가 생년월일 수집을 포함하는가. 모르는 버전이면 아니라고 본다.
     * 문자열 대소가 아니라 VERSIONS 안의 순서로 비교한다
     */
    public static boolean coversBirthDate(String version) {
        if (version == null) {
            return false;
        }
        int index = VERSIONS.indexOf(version);
        return index >= 0 && index >= VERSIONS.indexOf(BIRTH_DATE_SINCE);
    }
}
