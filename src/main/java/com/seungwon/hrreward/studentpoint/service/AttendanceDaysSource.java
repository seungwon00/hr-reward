package com.seungwon.hrreward.studentpoint.service;

import com.seungwon.hrreward.studentattendance.domain.AttendanceCount;
import com.seungwon.hrreward.studentattendance.service.StudentAttendanceQueryService;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardMetric;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** 출석한 날 수: 수업 있는 날 그 수업에 연결된 방문이 있으면 1 (지각 포함, 사유 결석 제외) */
@Component
@RequiredArgsConstructor
public class AttendanceDaysSource implements StudentMetricSource {

    private final StudentAttendanceQueryService attendanceQueryService;

    @Override
    public StudentRewardMetric metric() {
        return StudentRewardMetric.ATTENDANCE_DAYS;
    }

    @Override
    public int count(Long storeId, Long studentId, LocalDate from, LocalDate to) {
        return AttendanceCount.attendanceDays(attendanceQueryService.judge(storeId, studentId, from, to));
    }
}
