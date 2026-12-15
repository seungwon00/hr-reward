package com.seungwon.hrreward.student.domain;

/**
 * PENDING_CONSENT: 학부모 앱 동의 대기 (후속 PR). 원장이 서면 동의를 기록하며 등록하면 바로 ACTIVE.
 * ACTIVE: PIN이 있고 출석할 수 있다. LEFT: 퇴원(보관 기간 뒤 파기). CONSENT_WITHDRAWN: 동의 철회(곧 파기)
 */
public enum StudentStatus {
    PENDING_CONSENT,
    ACTIVE,
    LEFT,
    CONSENT_WITHDRAWN
}
