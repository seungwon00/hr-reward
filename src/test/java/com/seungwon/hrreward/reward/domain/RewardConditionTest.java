package com.seungwon.hrreward.reward.domain;

import com.seungwon.hrreward.closing.domain.AttendanceTally;
import com.seungwon.hrreward.global.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RewardConditionTest {

    // scheduleCount, workDayCount, workMinutes, late, earlyLeave, absent, missing, unscheduled
    private static AttendanceTally tally(int schedules, int workMinutes, int late, int early, int absent, int missing) {
        return new AttendanceTally(schedules, schedules, workMinutes, late, early, absent, missing, 0);
    }

    @Test
    void perfectAttendanceNeedsNoIssuesAndEnoughSchedules() {
        RewardCondition perfect = new RewardCondition(RewardRuleType.PERFECT_ATTENDANCE, 12, null);

        assertThat(perfect.isMetBy(tally(12, 0, 0, 0, 0, 0))).isTrue();
        // 일정이 1개뿐이면 개근이 아니다
        assertThat(perfect.isMetBy(tally(11, 0, 0, 0, 0, 0))).isFalse();
        assertThat(perfect.isMetBy(tally(20, 0, 1, 0, 0, 0))).isFalse();
        assertThat(perfect.isMetBy(tally(20, 0, 0, 1, 0, 0))).isFalse();
        assertThat(perfect.isMetBy(tally(20, 0, 0, 0, 1, 0))).isFalse();
        assertThat(perfect.isMetBy(tally(20, 0, 0, 0, 0, 1))).isFalse();
    }

    @Test
    void workHoursCompareWorkMinutes() {
        RewardCondition hours = new RewardCondition(RewardRuleType.WORK_HOURS, null, 80 * 60);

        assertThat(hours.isMetBy(tally(0, 80 * 60, 3, 0, 1, 1))).isTrue(); // 지각·결근과 무관
        assertThat(hours.isMetBy(tally(0, 80 * 60 - 1, 0, 0, 0, 0))).isFalse();
    }

    @Test
    void parametersMustMatchType() {
        assertThatThrownBy(() -> new RewardCondition(RewardRuleType.PERFECT_ATTENDANCE, null, null))
                .extracting("errorCode").isEqualTo(ErrorCode.REWARD_RULE_INVALID);
        // 일정 수는 1~100 (분할 근무가 있으면 한 달 31회를 넘을 수 있다)
        assertThatCode(() -> new RewardCondition(RewardRuleType.PERFECT_ATTENDANCE, 100, null)).doesNotThrowAnyException();
        assertThatThrownBy(() -> new RewardCondition(RewardRuleType.PERFECT_ATTENDANCE, 101, null))
                .extracting("errorCode").isEqualTo(ErrorCode.REWARD_RULE_INVALID);
        assertThatThrownBy(() -> new RewardCondition(RewardRuleType.PERFECT_ATTENDANCE, 0, null))
                .extracting("errorCode").isEqualTo(ErrorCode.REWARD_RULE_INVALID);
        assertThatThrownBy(() -> new RewardCondition(RewardRuleType.PERFECT_ATTENDANCE, 12, 600))
                .extracting("errorCode").isEqualTo(ErrorCode.REWARD_RULE_INVALID);
        assertThatThrownBy(() -> new RewardCondition(RewardRuleType.WORK_HOURS, null, 0))
                .extracting("errorCode").isEqualTo(ErrorCode.REWARD_RULE_INVALID);
    }
}
