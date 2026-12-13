package com.seungwon.hrreward.reward.dto.response;

import com.seungwon.hrreward.reward.domain.RewardRuleType;

import java.time.LocalDate;

/**
 * 이번 달 보상 진행 상황 (켜진 규칙 1개). 마감 전이라 지금 기준 실시간 계산이고, 실제 지급은 마감 스냅샷으로 판단한다.
 * 개근: scheduleCount(이번 달 전체 일정), remainingSchedules(출근 전 일정), 개근을 깬 첫 기록(failureDate, failureKind)
 * 누적 근무: workMinutes(퇴근 완료 실근무), remainingMinutes
 * 대타 N회: coverCount(받은 대타 근무를 퇴근까지 마친 횟수), remainingCovers
 */
public record RewardProgressResponse(
        Long ruleId,
        RewardRuleType type,
        String name,
        String couponName,
        int quantity,
        Status status,
        Integer minScheduleCount,
        Integer scheduleCount,
        Integer remainingSchedules,
        LocalDate failureDate,
        FailureKind failureKind,
        Integer minWorkMinutes,
        Integer workMinutes,
        Integer remainingMinutes,
        Integer minCoverCount,
        Integer coverCount,
        Integer remainingCovers
) {

    public enum Status {
        /** 진행 중 (개근 유지 중, 누적 근무·대타 N회 미달) */
        ON_TRACK,
        /** 누적 근무·대타 N회 달성 */
        ACHIEVED,
        /** 개근을 깨는 기록이 생김 */
        MISSED,
        /** 이번 달 일정이 최소 일정 수보다 적음 */
        NOT_ELIGIBLE
    }

    public enum FailureKind {
        ABSENT, MISSING_CLOCK_OUT, LATE, EARLY_LEAVE
    }
}
