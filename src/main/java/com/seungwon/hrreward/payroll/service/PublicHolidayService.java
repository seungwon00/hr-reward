package com.seungwon.hrreward.payroll.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.payroll.dto.response.HolidayResponse;
import com.seungwon.hrreward.payroll.dto.response.HolidayYearResponse;
import com.seungwon.hrreward.payroll.repository.PublicHolidayRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.Month;
import java.util.Comparator;

/** 관공서 공휴일 조회 (매장과 무관한 플랫폼 표). 추가·정정은 마이그레이션으로만 */
@Slf4j
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PublicHolidayService {

    public static final int MIN_YEAR = 2000;
    public static final int MAX_YEAR = 2100;

    private final PublicHolidayRepository holidayRepository;
    private final Clock clock;

    public HolidayYearResponse getYear(int year) {
        requireYearInRange(year);
        return new HolidayYearResponse(year, lastDataYear(),
                holidayRepository.findByHolidayDateBetween(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31))
                        .stream()
                        .map(HolidayResponse::from)
                        .sorted(Comparator.comparing(HolidayResponse::date))
                        .toList());
    }

    /**
     * 11월 이후인데 다음 해 공휴일이 한 건도 없으면 true. 그대로 해를 넘기면 급여 계산에서 휴일 가산이 빠지므로
     * 서버 시작 때 경고를 남겨 마이그레이션 추가를 잊지 않게 한다
     */
    public boolean isNextYearMissing() {
        LocalDate today = LocalDate.now(clock);
        if (today.getMonthValue() < Month.NOVEMBER.getValue()) {
            return false;
        }
        int next = today.getYear() + 1;
        return holidayRepository.countByHolidayDateBetween(LocalDate.of(next, 1, 1), LocalDate.of(next, 12, 31)) == 0;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void warnIfNextYearMissing() {
        if (isNextYearMissing()) {
            log.warn("{}년 관공서 공휴일 데이터가 없습니다. public_holidays 마이그레이션을 추가하세요 "
                    + "(없으면 급여 계산에서 휴일 가산이 빠집니다).", LocalDate.now(clock).getYear() + 1);
        }
    }

    // 연간 조회 API 공용 연도 범위 검사
    public static void requireYearInRange(int year) {
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw new BusinessException(ErrorCode.INVALID_INPUT,
                    "연도는 " + MIN_YEAR + "~" + MAX_YEAR + " 사이여야 합니다.");
        }
    }

    private Integer lastDataYear() {
        return holidayRepository.findTopByOrderByHolidayDateDesc()
                .map(h -> h.getHolidayDate().getYear())
                .orElse(null);
    }
}
