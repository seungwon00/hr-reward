package com.seungwon.hrreward.closing.dto.response;

import com.seungwon.hrreward.closing.domain.AttendanceClosingSummary;
import com.seungwon.hrreward.closing.domain.AttendanceTally;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;

// 직원별 근태 요약. 마감된 달이면 스냅샷, 아니면 실시간 미리보기 값
public record MemberSummaryResponse(
        Long memberId,
        String memberName,
        StoreMemberStatus memberStatus,
        int scheduleCount,
        int workDayCount,
        int workMinutes,
        int lateCount,
        int earlyLeaveCount,
        int absentCount,
        int missingClockOutCount,
        int unscheduledCount,
        int swapSentCount,
        int swapTakenCount,
        int swapCoveredCount
) {

    public static MemberSummaryResponse of(StoreMember member, StoreMemberStatus status, AttendanceTally tally) {
        return new MemberSummaryResponse(member.getId(), member.getUser().getName(), status,
                tally.scheduleCount(), tally.workDayCount(), tally.workMinutes(), tally.lateCount(),
                tally.earlyLeaveCount(), tally.absentCount(), tally.missingClockOutCount(), tally.unscheduledCount(),
                tally.swapSentCount(), tally.swapTakenCount(), tally.swapCoveredCount());
    }

    public static MemberSummaryResponse preview(StoreMember member, AttendanceTally tally) {
        return of(member, member.getStatus(), tally);
    }

    public static MemberSummaryResponse from(AttendanceClosingSummary summary) {
        return of(summary.getMember(), summary.getMemberStatus(), summary.toTally());
    }
}
