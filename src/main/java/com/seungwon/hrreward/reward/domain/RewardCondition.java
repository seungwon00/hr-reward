package com.seungwon.hrreward.reward.domain;

import com.seungwon.hrreward.closing.domain.AttendanceTally;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;

/**
 * 규칙 조건. 규칙에 있고, 보상 후보에는 계산 시점 값으로 복사된다.
 * 판정 입력은 마감 스냅샷(또는 진행 상황용 실시간 집계)의 {@link AttendanceTally}뿐이다
 */
public record RewardCondition(RewardRuleType type, Integer minScheduleCount, Integer minWorkMinutes,
                              Integer minCoverCount) {

    public static final int MAX_SCHEDULE_COUNT = 100; // 분할 근무가 있으면 한 달 31회를 넘을 수 있다
    public static final int MAX_WORK_HOURS = 744; // 31일 × 24시간
    public static final int MAX_COVER_COUNT = 31;

    public RewardCondition {
        boolean valid = switch (type) {
            case PERFECT_ATTENDANCE -> minScheduleCount != null && minScheduleCount >= 1
                    && minScheduleCount <= MAX_SCHEDULE_COUNT && minWorkMinutes == null && minCoverCount == null;
            case WORK_HOURS -> minWorkMinutes != null && minWorkMinutes > 0
                    && minWorkMinutes <= MAX_WORK_HOURS * 60 && minScheduleCount == null && minCoverCount == null;
            case SHIFT_COVER -> minCoverCount != null && minCoverCount >= 1 && minCoverCount <= MAX_COVER_COUNT
                    && minScheduleCount == null && minWorkMinutes == null;
        };
        if (!valid) {
            throw new BusinessException(ErrorCode.REWARD_RULE_INVALID);
        }
    }

    public boolean isMetBy(AttendanceTally tally) {
        return switch (type) {
            case PERFECT_ATTENDANCE -> hasNoIssue(tally) && tally.scheduleCount() >= minScheduleCount;
            case WORK_HOURS -> tally.workMinutes() >= minWorkMinutes;
            // 개근과 달리 지각·결근 같은 "문제 없음" 조건은 없다
            case SHIFT_COVER -> tally.swapCoveredCount() >= minCoverCount;
        };
    }

    /** 개근을 깨는 기록이 없는지: 지각·조퇴·결근·미퇴근 0회 (일정 외 근무는 무관) */
    public static boolean hasNoIssue(AttendanceTally tally) {
        return tally.lateCount() == 0 && tally.earlyLeaveCount() == 0 && tally.absentCount() == 0
                && tally.missingClockOutCount() == 0;
    }
}
