package com.seungwon.hrreward.reward.domain;

public enum RewardRuleType {
    /** 개근: 지각·조퇴·결근·미퇴근 0회 + 일정 N회 이상 */
    PERFECT_ATTENDANCE,
    /** 누적 근무: 실근무 N분 이상 (화면은 시간 단위) */
    WORK_HOURS,
    /** 대타 N회: 받은 대타 근무를 퇴근까지 마친(COMPLETED) 횟수 N회 이상 */
    SHIFT_COVER
}
