package com.seungwon.hrreward.attendance.dto.response;

import java.util.List;

// 관리자 화면 "승인 대기 N건"
public record PendingCorrectionsResponse(int count, List<CorrectionRequestResponse> requests) {

    public static PendingCorrectionsResponse of(List<CorrectionRequestResponse> requests) {
        return new PendingCorrectionsResponse(requests.size(), requests);
    }
}
