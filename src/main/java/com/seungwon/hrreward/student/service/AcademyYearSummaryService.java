package com.seungwon.hrreward.student.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.payroll.service.PublicHolidayService;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.AcademyClass;
import com.seungwon.hrreward.student.dto.response.AcademyYearSummaryResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 학원 연간 달력: 날짜별 회차 수와 휴원(학원 전체)·휴강(수업별).
 * 원장님·실장님은 전체 또는 teacherId 한 명, 강사는 본인 수업만 (teacherId를 비우면 본인, 다른 사람이면 403).
 * 다른 학원의 teacherId면 404
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AcademyYearSummaryService {

    private final StoreService storeService;
    private final StoreMemberService storeMemberService;
    private final SessionPlanService sessionPlanService;

    public AcademyYearSummaryResponse getYearSummary(Long storeId, Long userId, int year, Long teacherId) {
        storeService.requireAcademy(storeId);
        PublicHolidayService.requireYearInRange(year);
        return yearSummary(storeId, year, teacherTarget(storeId, userId, teacherId));
    }

    // 내 수업 연간 달력: 역할과 관계없이 본인이 담당하는 수업만 (원장님이 직접 가르치는 경우도)
    public AcademyYearSummaryResponse getMyYearSummary(Long storeId, Long userId, int year) {
        storeService.requireAcademy(storeId);
        PublicHolidayService.requireYearInRange(year);
        return yearSummary(storeId, year, storeMemberService.getActor(storeId, userId).memberId());
    }

    private AcademyYearSummaryResponse yearSummary(Long storeId, int year, Long teacher) {
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate to = LocalDate.of(year, 12, 31);

        List<AcademyClass> classes = sessionPlanService.classesOf(storeId, teacher);
        Set<Long> classIds = classes.stream().map(AcademyClass::getId).collect(Collectors.toSet());
        List<AcademyYearSummaryResponse.Day> days = sessionPlanService.sessionCounts(storeId, classIds, from, to)
                .entrySet().stream()
                .map(e -> new AcademyYearSummaryResponse.Day(e.getKey(), e.getValue()))
                .toList();
        // 강사 한 명을 보면 학원 전체 휴원과 그 강사 수업의 휴강만
        List<AcademyYearSummaryResponse.Closure> closures = sessionPlanService.holidaysBetween(storeId, from, to)
                .stream()
                .filter(h -> teacher == null || h.getAcademyClass() == null
                        || classIds.contains(h.getAcademyClass().getId()))
                .map(AcademyYearSummaryResponse.Closure::from)
                .toList();
        return new AcademyYearSummaryResponse(year, storeService.getCreatedYear(storeId), days, closures);
    }

    // 집계할 강사 (null = 학원 전체)
    private Long teacherTarget(Long storeId, Long userId, Long teacherId) {
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        if (!actor.role().isAtLeast(StoreRole.MANAGER)) {
            if (teacherId != null && !teacherId.equals(actor.memberId())) {
                throw new BusinessException(ErrorCode.FORBIDDEN);
            }
            return actor.memberId();
        }
        return teacherId == null ? null : storeMemberService.getMember(storeId, teacherId).getId();
    }
}
