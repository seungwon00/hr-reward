package com.seungwon.hrreward.studentpoint.service;

import com.seungwon.hrreward.studentattendance.domain.AttendanceCount;
import com.seungwon.hrreward.studentattendance.service.StudentAttendanceQueryService;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardMetric;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** 개근한 달: 회차 1개 이상, 결석 0 (사유 결석은 결석 아님). 월 마감에서만 판정한다 */
@Component
@RequiredArgsConstructor
public class PerfectMonthSource implements StudentMetricSource {

    private final StudentAttendanceQueryService attendanceQueryService;

    @Override
    public StudentRewardMetric metric() {
        return StudentRewardMetric.PERFECT_MONTH;
    }

    @Override
    public int count(Long storeId, Long studentId, LocalDate from, LocalDate to) {
        return AttendanceCount.perfect(attendanceQueryService.judge(storeId, studentId, from, to)) ? 1 : 0;
    }

    @Override
    public boolean judgedOnClosing() {
        return true;
    }
}
