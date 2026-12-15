package com.seungwon.hrreward.studentpoint.service;

import com.seungwon.hrreward.studentattendance.domain.AttendanceCount;
import com.seungwon.hrreward.studentattendance.domain.JudgedSession;
import com.seungwon.hrreward.studentattendance.domain.SessionStatus;
import com.seungwon.hrreward.studentattendance.service.StudentAttendanceQueryService;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardMetric;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 출석한 날 수 (포인트 계산용): 수업 있는 날 그 수업에 연결된 방문이 있으면 1 (지각 포함, 사유 결석 제외).
 * <p>
 * 포인트만의 규칙 (설계 academy.md 5.4): 학원 안에 있는(열린) 방문은 그날 아직 시작하지 않은 수업에 연결된 것으로 본다.
 * 수업 60분보다 일찍 와도 등원하는 순간 적립돼 태블릿에서 바로 "+점"을 본다(등원 순간의 동기 부여).
 * 그 수업 시작 60분 전보다 일찍 하원하면 하원 때 다시 세면서 수업에 연결되지 않아 적립이 취소된다.
 * 보드·달력의 판정(StudentSessionPolicy)은 그대로 "수업 전"으로 둔다
 */
@Component
@RequiredArgsConstructor
public class AttendanceDaysSource implements StudentMetricSource {

    private final StudentAttendanceQueryService attendanceQueryService;
    private final Clock clock;

    @Override
    public StudentRewardMetric metric() {
        return StudentRewardMetric.ATTENDANCE_DAYS;
    }

    @Override
    public int count(Long storeId, Long studentId, LocalDate from, LocalDate to) {
        List<JudgedSession> sessions = attendanceQueryService.judge(storeId, studentId, from, to);
        Set<LocalDate> days = new HashSet<>();
        sessions.stream()
                .filter(s -> AttendanceCount.ATTENDED.contains(s.outcome().status()))
                .forEach(s -> days.add(s.session().date()));
        LocalDate today = LocalDate.now(clock);
        boolean comingUp = sessions.stream()
                .anyMatch(s -> s.session().date().equals(today) && s.outcome().status() == SessionStatus.UPCOMING);
        if (comingUp && attendanceQueryService.isInAcademyNow(studentId)) {
            days.add(today);
        }
        return days.size();
    }
}
