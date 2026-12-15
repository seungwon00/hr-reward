package com.seungwon.hrreward.student.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.AcademyClass;
import com.seungwon.hrreward.student.domain.AcademyHoliday;
import com.seungwon.hrreward.student.dto.request.AcademyHolidayRequest;
import com.seungwon.hrreward.student.dto.response.AcademyHolidayResponse;
import com.seungwon.hrreward.student.repository.AcademyHolidayRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

// 휴원(학원 전체)·휴강(반) 관리 (MANAGER 이상). 학생 출석 판정(후속 PR)에서 그날 회차를 빼는 데 쓴다
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AcademyHolidayService {

    private static final int MAX_RANGE_DAYS = 366;

    private final AcademyHolidayRepository holidayRepository;
    private final ClassroomService classroomService;
    private final StoreService storeService;

    public List<AcademyHolidayResponse> getHolidays(Long storeId, LocalDate from, LocalDate to) {
        storeService.requireAcademy(storeId);
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "기간은 1년 안에서 골라 주세요.");
        }
        return holidayRepository.findBetween(storeId, from, to).stream().map(AcademyHolidayResponse::from).toList();
    }

    @Transactional
    public AcademyHolidayResponse create(Long storeId, AcademyHolidayRequest request) {
        Store store = storeService.requireAcademy(storeId);
        AcademyClass academyClass = request.classId() == null ? null
                : classroomService.getClassOf(storeId, request.classId());
        if (holidayRepository.existsSame(storeId, request.date(), request.classId())) {
            throw new BusinessException(ErrorCode.ACADEMY_HOLIDAY_DUPLICATE);
        }
        AcademyHoliday holiday = AcademyHoliday.create(store, request.date(), academyClass, request.reason());
        try {
            holidayRepository.saveAndFlush(holiday);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.ACADEMY_HOLIDAY_DUPLICATE);
        }
        return AcademyHolidayResponse.from(holiday);
    }

    @Transactional
    public void delete(Long storeId, Long holidayId) {
        storeService.requireAcademy(storeId);
        AcademyHoliday holiday = holidayRepository.findByIdAndStoreId(holidayId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ACADEMY_HOLIDAY_NOT_FOUND));
        holidayRepository.delete(holiday);
    }
}
