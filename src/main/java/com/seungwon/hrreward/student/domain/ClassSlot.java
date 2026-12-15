package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 시간표 한 칸 (요일 + 시작·종료 시각). 자정을 넘기는 수업은 없다고 본다
 */
public record ClassSlot(DayOfWeek dayOfWeek, LocalTime startTime, LocalTime endTime) {

    public ClassSlot {
        if (!endTime.isAfter(startTime)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "수업 종료 시각은 시작 시각보다 늦어야 합니다.");
        }
    }

    // 같은 요일에서 시간이 겹치면 E006. 끝과 시작이 같은 것(15:00~16:00, 16:00~17:00)은 겹침이 아니다
    public static void requireNoOverlap(List<ClassSlot> slots) {
        Map<DayOfWeek, List<ClassSlot>> byDay = slots.stream().collect(Collectors.groupingBy(ClassSlot::dayOfWeek));
        for (List<ClassSlot> day : byDay.values()) {
            List<ClassSlot> sorted = day.stream().sorted(Comparator.comparing(ClassSlot::startTime)).toList();
            for (int i = 1; i < sorted.size(); i++) {
                if (sorted.get(i).startTime().isBefore(sorted.get(i - 1).endTime())) {
                    throw new BusinessException(ErrorCode.CLASS_SCHEDULE_OVERLAP);
                }
            }
        }
    }
}
