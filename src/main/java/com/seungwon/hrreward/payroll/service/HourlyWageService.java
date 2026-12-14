package com.seungwon.hrreward.payroll.service;

import com.seungwon.hrreward.closing.service.AttendanceClosingService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.payroll.domain.HourlyWage;
import com.seungwon.hrreward.payroll.domain.MinimumWage;
import com.seungwon.hrreward.payroll.dto.request.HourlyWageCreateRequest;
import com.seungwon.hrreward.payroll.dto.request.HourlyWageUpdateRequest;
import com.seungwon.hrreward.payroll.dto.response.HourlyWageResponse;
import com.seungwon.hrreward.payroll.repository.HourlyWageRepository;
import com.seungwon.hrreward.payroll.repository.MinimumWageRepository;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 시급 이력 (매장 기본 + 직원 덮어쓰기). 쓰기는 매장 행 공유 락을 먼저 잡아 마감(배타 락)과 직렬화하고,
 * 마감된 기간에 영향을 주는 행(그 날 이후에 끝나는 활성 마감이 있는 행)은 추가·수정·삭제할 수 없다 (Y003)
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class HourlyWageService {

    private final HourlyWageRepository wageRepository;
    private final MinimumWageRepository minimumWageRepository;
    private final StoreService storeService;
    private final StoreMemberService storeMemberService;
    private final UserService userService;
    private final AttendanceClosingService closingService;

    // memberId가 null이면 매장 기본 시급 이력
    public List<HourlyWageResponse> getHistory(Long storeId, Long memberId) {
        if (memberId != null) {
            storeMemberService.getMember(storeId, memberId);
        }
        return wageRepository.findHistory(storeId, memberId).stream()
                .map(w -> response(storeId, w))
                .toList();
    }

    @Transactional
    public HourlyWageResponse create(Long storeId, Long userId, HourlyWageCreateRequest request) {
        Store store = storeService.lockForShare(storeId);
        StoreMember member = request.memberId() == null ? null : storeMemberService.getMember(storeId, request.memberId());
        requireNotClosed(storeId, request.effectiveFrom());
        if (wageRepository.existsSameDate(storeId, request.memberId(), request.effectiveFrom())) {
            throw new BusinessException(ErrorCode.HOURLY_WAGE_DUPLICATE_DATE);
        }
        HourlyWage wage = HourlyWage.create(store, member, request.hourlyWage(), request.effectiveFrom(),
                userService.getReference(userId));
        try {
            wageRepository.saveAndFlush(wage);
        } catch (DataIntegrityViolationException e) {
            // 동시에 같은 날짜를 넣으면 유니크 제약이 막는다
            throw new BusinessException(ErrorCode.HOURLY_WAGE_DUPLICATE_DATE);
        }
        return response(storeId, wage);
    }

    @Transactional
    public HourlyWageResponse changeWage(Long storeId, Long wageId, HourlyWageUpdateRequest request) {
        storeService.lockForShare(storeId);
        HourlyWage wage = find(storeId, wageId);
        requireNotClosed(storeId, wage.getEffectiveFrom());
        wage.changeWage(request.hourlyWage());
        return response(storeId, wage);
    }

    @Transactional
    public void delete(Long storeId, Long wageId) {
        storeService.lockForShare(storeId);
        HourlyWage wage = find(storeId, wageId);
        requireNotClosed(storeId, wage.getEffectiveFrom());
        wageRepository.delete(wage);
    }

    // 시급 행이 하나라도 있으면 급여 기능을 쓰는 매장
    boolean usesWages(Long storeId) {
        return wageRepository.existsByStoreId(storeId);
    }

    List<HourlyWage> findAll(Long storeId) {
        return wageRepository.findAllByStore(storeId);
    }

    private HourlyWage find(Long storeId, Long wageId) {
        return wageRepository.findByIdAndStoreId(wageId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.HOURLY_WAGE_NOT_FOUND));
    }

    private void requireNotClosed(Long storeId, LocalDate effectiveFrom) {
        if (closingService.hasActiveClosingOnOrAfter(storeId, effectiveFrom)) {
            throw new BusinessException(ErrorCode.HOURLY_WAGE_IN_CLOSED_PERIOD);
        }
    }

    private HourlyWageResponse response(Long storeId, HourlyWage wage) {
        BigDecimal minimum = minimumWageRepository.findById(wage.getEffectiveFrom().getYear())
                .map(MinimumWage::getHourlyWage).orElse(null);
        boolean editable = !closingService.hasActiveClosingOnOrAfter(storeId, wage.getEffectiveFrom());
        return HourlyWageResponse.of(wage, editable, minimum);
    }
}
