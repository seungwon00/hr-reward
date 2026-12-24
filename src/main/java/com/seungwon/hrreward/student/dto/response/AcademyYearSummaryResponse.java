package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.AcademyHoliday;

import java.time.LocalDate;
import java.util.List;

/**
 * 연간 달력용 날짜별 수업 회차 수 (회차가 없는 날은 빠진다)와 휴원·휴강.
 *
 * @param storeFirstYear 학원을 만든 해 (연도 이동의 ◀ 끝)
 */
public record AcademyYearSummaryResponse(int year, int storeFirstYear, List<Day> days, List<Closure> closures) {

    public record Day(LocalDate date, int sessionCount) {
    }

    public enum Scope { ACADEMY, CLASS }

    public record Closure(LocalDate date, Scope scope, Long classId, String className, String reason) {

        public static Closure from(AcademyHoliday holiday) {
            var academyClass = holiday.getAcademyClass();
            return academyClass == null
                    ? new Closure(holiday.getHolidayDate(), Scope.ACADEMY, null, null, holiday.getReason())
                    : new Closure(holiday.getHolidayDate(), Scope.CLASS, academyClass.getId(), academyClass.getName(),
                    holiday.getReason());
        }
    }
}
