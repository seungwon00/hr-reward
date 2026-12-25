package com.seungwon.hrreward.student.dto.response;

/**
 * 인쇄용 보호자 동의서에 들어갈 값. 문안은 웹에 있고, 버전은 서버가 기록하는 값과 같다
 * @param graceDays 보호자 앱 철회 뒤 파기까지 기다리는 날
 */
public record ConsentFormResponse(String academyName, String consentVersion, int retentionDaysAfterLeave,
                                  int graceDays) {
}
