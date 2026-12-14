package com.seungwon.hrreward.closing.dto.response;

import com.seungwon.hrreward.attendance.dto.response.CorrectedRecordResponse;
import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.closing.service.ClosingPayrollChecker;
import com.seungwon.hrreward.closing.service.ClosingRewardChecker;
import com.seungwon.hrreward.shiftswap.dto.response.SwapResponse;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/**
 * 근태 마감 화면의 한 달.
 * - summaries: CLOSED면 마감 스냅샷, 아니면 지금 기준 미리보기
 * - blockers: 마감을 막는 근무 (출근 전인데 일정이 안 끝났거나 근무 중). CLOSED면 비어 있다
 * - history: 이 달의 마감·취소 이력, 최신순
 * - cancelable: 마감됐고 보상이 한 건도 지급되지 않았을 때
 * - rewards: 마감된 달의 보상 후보 수 (그 외 null)
 * - corrections: 수정된 기록(원본·반영 시각, 사유, 한 사람). 마감 전 달만, CLOSED면 비어 있다
 * - pendingCorrectionCount: 원래 귀속일이나 새 귀속일이 이 달인 승인 대기 요청 수. 1 이상이면 마감할 수 없다
 * - swaps: 근무 시작일이 이 달인 확정(TAKEN)·되돌린(REVERTED) 대타 내역, 근무 시작순
 * - payrollWarnings: 마감하면 확정될 급여의 경고 (끝난 달의 마감 전, 사장님에게만). blocking이 있으면 마감할 수 없다
 *   (5인 이상 여부 미선택이면 매니저 화면에서도 closable=false)
 */
public record ClosingMonthResponse(
        YearMonth yearMonth,
        LocalDate periodStart,
        LocalDate periodEnd,
        Status status,
        ClosingResponse closing,
        List<MemberSummaryResponse> summaries,
        List<WorkItemResponse> blockers,
        List<ClosingResponse> history,
        boolean closable,
        boolean cancelable,
        ClosingRewardChecker.RewardCounts rewards,
        List<CorrectedRecordResponse> corrections,
        long pendingCorrectionCount,
        List<SwapResponse> swaps,
        List<ClosingPayrollChecker.Warning> payrollWarnings
) {

    public enum Status {
        /** 이번 달 또는 미래 달 */
        NOT_ENDED,
        /** 끝났지만 마감 전 */
        OPEN,
        CLOSED
    }
}
