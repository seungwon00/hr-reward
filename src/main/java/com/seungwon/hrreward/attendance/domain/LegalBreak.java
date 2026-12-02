package com.seungwon.hrreward.attendance.domain;

/**
 * 근로기준법 제54조 휴게시간: 실근무 4시간 이상이면 30분, 8시간 이상이면 1시간 이상.
 * 근무 길이(휴게 포함)로 환산하면 4시간 미만 0분, 4시간 ~ 8시간 30분 미만 30분, 8시간 30분 이상 60분.
 * 웹(lib/schedule.ts legalMinimumBreakMinutes)과 같은 표를 쓴다.
 */
public final class LegalBreak {

    private LegalBreak() {
    }

    public static long minimumForShiftLength(long shiftLengthMinutes) {
        if (shiftLengthMinutes >= 8 * 60 + 30) {
            return 60;
        }
        if (shiftLengthMinutes >= 4 * 60) {
            return 30;
        }
        return 0;
    }
}
