package com.seungwon.hrreward.attendance.dto.response;

// 승인·거절·취소 결과. item은 승인으로 반영된 근무 항목 (거절·취소면 null)
public record CorrectionDecisionResponse(CorrectionRequestResponse request, WorkItemResponse item) {
}
