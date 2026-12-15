package com.seungwon.hrreward.student.dto.response;

/**
 * 인쇄용 보호자 동의서에 들어갈 값. 문안은 웹에 있고, 버전은 서버가 기록하는 값과 같다
 */
public record ConsentFormResponse(String academyName, String consentVersion, int retentionDaysAfterLeave) {
}
