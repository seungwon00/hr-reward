package com.seungwon.hrreward.studentaccount.dto.response;

import com.seungwon.hrreward.studentaccount.domain.StudentAccountConsentText;

import java.util.List;

// 학생 계정 안내·동의 문안 (버전 + 본문). 동의할 때 이 버전을 그대로 보낸다
public record StudentAccountConsentFormResponse(String version, String title, List<String> items, String purpose,
                                                String retention, String withdrawal) {

    public static StudentAccountConsentFormResponse from(StudentAccountConsentText text) {
        return new StudentAccountConsentFormResponse(text.version(), text.title(), text.items(), text.purpose(),
                text.retention(), text.withdrawal());
    }
}
