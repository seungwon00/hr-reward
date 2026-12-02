package com.seungwon.hrreward.schedule.service;

import java.util.Collection;
import java.util.Set;

/**
 * 일정에 출근 기록이 연결됐는지 확인하는 포트. 구현은 attendance 도메인에 있다.
 * attendance → schedule 방향으로만 의존하도록, schedule은 attendance 클래스를 직접 알지 않고 이 인터페이스만 쓴다.
 */
public interface ScheduleAttendanceChecker {

    boolean hasAttendance(Long scheduleId);

    // 주어진 일정 중 출근 기록이 연결된 일정 id
    Set<Long> scheduleIdsWithAttendance(Collection<Long> scheduleIds);
}
