package com.seungwon.hrreward.attendance.dto.response;

import com.seungwon.hrreward.attendance.domain.CorrectionPendingReason;

/**
 * 기록 수정·추가 결과.
 * - APPLIED: 바로 반영됨. item은 반영된 근무 항목, request는 null
 * - PENDING: 승인 대기 요청이 됨. pendingReason으로 이유를 구분한다
 *   (MANAGER_REVIEWED면 웹에서 "사장님이 확인한 기록이라 승인이 필요해요" 안내).
 *   item은 아직 바뀌지 않은 근무 항목(일정 없는 추가 요청이면 null)
 */
public record CorrectionResultResponse(
        Result result,
        CorrectionPendingReason pendingReason,
        WorkItemResponse item,
        CorrectionRequestResponse request
) {

    public enum Result {
        APPLIED, PENDING
    }

    public static CorrectionResultResponse applied(WorkItemResponse item) {
        return new CorrectionResultResponse(Result.APPLIED, null, item, null);
    }

    public static CorrectionResultResponse pending(WorkItemResponse item, CorrectionRequestResponse request) {
        return new CorrectionResultResponse(Result.PENDING, request.pendingReason(), item, request);
    }
}
