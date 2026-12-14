package com.seungwon.hrreward.payroll.domain;

import java.time.LocalDate;

/**
 * 주휴 판정용 일정 1건: 그 직원이 지금 담당하는 일정(대타로 받은 일정 포함, 넘긴 일정 제외).
 * date는 일정 시작일, scheduledMinutes는 일정 길이 - 휴게 (웹 weekWorkMinutes와 같은 값)
 */
public record ScheduledShift(LocalDate date, long scheduledMinutes, Attendance attendance) {

    public enum Attendance {
        /** 출근함 (퇴근 완료·근무 중·퇴근 누락). 지각·조퇴도 출근이다 */
        ATTENDED,
        /** 결근 */
        ABSENT,
        /** 아직 지나지 않음 (예상에서는 개근 예정으로 본다) */
        UPCOMING
    }

    public ScheduledShift {
        if (scheduledMinutes < 0) {
            throw new IllegalArgumentException("소정근로시간은 0 이상이어야 한다");
        }
    }
}
