package com.seungwon.hrreward.guardian.dto.response;

import java.time.LocalDateTime;

/**
 * 보호자 앱 동의 화면: 학원이 인쇄하는 동의서와 같은 문안(웹 ConsentFormDocument)을 그리는 데 필요한 값과 내 앱 동의
 * @param consentVersion 지금 문안 버전 (동의할 때 이 값을 보낸다)
 * @param graceDays 앱 철회 뒤 파기까지 기다리는 날
 * @param myConsent 이 보호자의 유효한 앱 동의 (그 뒤 철회가 있으면 없음). 없으면 null
 */
public record ChildConsentFormResponse(Long studentId, String studentName, String academyName, String consentVersion,
                                       int retentionDaysAfterLeave, int graceDays, MyConsent myConsent) {

    /** @param upToDate 지금 문안으로 한 동의인가 (아니면 다시 동의할 수 있다) */
    public record MyConsent(String consentVersion, LocalDateTime agreedAt, boolean upToDate) {
    }
}
