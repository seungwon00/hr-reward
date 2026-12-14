package com.seungwon.hrreward.payroll.service;

import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.attendance.service.AttendanceService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.payroll.domain.HourlyWage;
import com.seungwon.hrreward.payroll.domain.MemberPayProfile;
import com.seungwon.hrreward.payroll.domain.MinimumWage;
import com.seungwon.hrreward.payroll.domain.MinimumWageTable;
import com.seungwon.hrreward.payroll.domain.PayrollCalculator;
import com.seungwon.hrreward.payroll.domain.PayrollInput;
import com.seungwon.hrreward.payroll.domain.PayrollResult;
import com.seungwon.hrreward.payroll.domain.PublicHoliday;
import com.seungwon.hrreward.payroll.domain.SocialInsuranceRate;
import com.seungwon.hrreward.payroll.domain.SocialInsuranceRates;
import com.seungwon.hrreward.payroll.domain.StorePaySettings;
import com.seungwon.hrreward.payroll.domain.WageTable;
import com.seungwon.hrreward.payroll.dto.response.PayrollMonthResponse;
import com.seungwon.hrreward.payroll.dto.response.PayrollRowResponse;
import com.seungwon.hrreward.payroll.repository.MinimumWageRepository;
import com.seungwon.hrreward.payroll.repository.PublicHolidayRepository;
import com.seungwon.hrreward.payroll.repository.SocialInsuranceRateRepository;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.service.StoreMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 이번 달 예상 급여 미리보기 (조회 시 계산, 저장하지 않음). 근무 항목은 지금 기준 판정이라
 * 출퇴근 수정·대타가 생기면 다음 조회부터 반영된다.
 * 주휴·연장 판정을 위해 그 달과 걸친 주(월~일) 전체의 근무 항목을 읽는다 (최대 6주 = 42일)
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PayrollService {

    private final AttendanceService attendanceService;
    private final StoreMemberService storeMemberService;
    private final PaySettingsService paySettingsService;
    private final HourlyWageService hourlyWageService;
    private final MinimumWageRepository minimumWageRepository;
    private final PublicHolidayRepository holidayRepository;
    private final SocialInsuranceRateRepository insuranceRateRepository;

    // 사장님: 그 달에 근무나 주휴가 있는 직원 전부
    public PayrollMonthResponse getMonth(Long storeId, YearMonth month) {
        MonthPayroll payroll = calculateMonth(storeId, month);
        List<PayrollRowResponse> rows = payroll.members().stream()
                .filter(MemberPayroll::hasPay)
                .map(MemberPayroll::toResponse)
                .toList();
        return new PayrollMonthResponse(month, payroll.settings().getWorkforceSize(),
                payroll.insuranceProvisional(), PayrollMonthResponse.Totals.of(rows), rows);
    }

    /** 그 달 근무 항목이 있는 직원 전부의 계산 결과 (직원 id 순). 미리보기와 마감 명세서가 같은 계산을 쓴다 */
    MonthPayroll calculateMonth(Long storeId, YearMonth month) {
        Context context = context(storeId, month);
        Map<Long, List<WorkItemResponse>> byMember = attendanceService
                .getRecords(storeId, null, context.from(), context.to()).stream()
                .collect(Collectors.groupingBy(WorkItemResponse::memberId));
        Map<Long, MemberPayProfile> profiles = paySettingsService.findProfiles(byMember.keySet());
        List<MemberPayroll> members = storeMemberService.findMembers(storeId, byMember.keySet()).stream()
                .sorted(Comparator.comparing(StoreMember::getId))
                .map(member -> calculate(context, member, profiles.get(member.getId()), byMember.get(member.getId())))
                .toList();
        return new MonthPayroll(context.settings(), context.insuranceProvisional(), members);
    }

    // 직원 본인 (매장이 공개를 끄면 403 Y004). 근무가 없어도 빈 행을 돌려준다
    public PayrollRowResponse getMine(Long storeId, Long userId, YearMonth month) {
        Context context = context(storeId, month);
        if (!context.settings().isPayrollVisibleToEmployees()) {
            throw new BusinessException(ErrorCode.PAYROLL_HIDDEN);
        }
        StoreMember member = storeMemberService.getActiveMemberOfUser(storeId, userId);
        List<WorkItemResponse> items = attendanceService.getRecords(storeId, member.getId(), context.from(), context.to());
        return calculate(context, member, paySettingsService.findProfile(member.getId()), items).toResponse();
    }

    private MemberPayroll calculate(Context context, StoreMember member, MemberPayProfile profile,
                                    List<WorkItemResponse> items) {
        PayrollInputs.Converted converted = PayrollInputs.from(items, context.month());
        PayrollResult result = PayrollCalculator.calculate(new PayrollInput(context.month(), converted.worked(),
                converted.scheduled(), context.wagesOf(member.getId()), context.minimumWages(), context.holidays(),
                profile.getWeeklyHoliday(), context.settings().getWorkforceSize(), profile.getDeductionType(),
                context.insuranceRates(), employedUntil(member), converted.unscheduledMissingClockOuts()));
        int estimatedShifts = (int) converted.worked().stream()
                .filter(w -> w.estimated() && YearMonth.from(w.attributedDate()).equals(context.month()))
                .count();
        return new MemberPayroll(member, profile, result, estimatedShifts, converted.unscheduledMissingClockOuts());
    }

    private Context context(Long storeId, YearMonth month) {
        LocalDate from = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate to = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
        Optional<SocialInsuranceRate> rates = insuranceRateRepository.findById(month.getYear());
        return new Context(month, from, to, paySettingsService.findSettings(storeId),
                hourlyWageService.findAll(storeId),
                new MinimumWageTable(minimumWageRepository.findAll().stream()
                        .collect(Collectors.toMap(MinimumWage::getYear, MinimumWage::getHourlyWage))),
                holidayRepository.findByHolidayDateBetween(from, to).stream()
                        .map(PublicHoliday::getHolidayDate).collect(Collectors.toSet()),
                rates.map(SocialInsuranceRate::toRates).orElse(null),
                rates.map(SocialInsuranceRate::isProvisional).orElse(false));
    }

    /**
     * 퇴사한 직원의 마지막 재직일 (주휴: 그 주 일요일까지 재직해야 지급). 퇴사 시각을 따로 저장하지 않아서
     * 퇴사 처리로 마지막으로 바뀐 시각(updatedAt)의 날짜로 본다 (근사)
     */
    private static LocalDate employedUntil(StoreMember member) {
        return member.getStatus() == StoreMemberStatus.LEFT ? member.getUpdatedAt().toLocalDate() : null;
    }

    /** 한 달 계산: 계산에 쓴 매장 설정, 4대보험 요율이 잠정인지, 직원별 결과 */
    record MonthPayroll(StorePaySettings settings, boolean insuranceProvisional, List<MemberPayroll> members) {
    }

    /** 직원 한 명의 결과. estimatedShifts: 일정대로 추정한 퇴근 누락 건수, unscheduledMissing: 일정 외 퇴근 누락 건수 */
    record MemberPayroll(StoreMember member, MemberPayProfile profile, PayrollResult result, int estimatedShifts,
                         int unscheduledMissing) {

        // 근무나 주휴가 있는 직원만 표·명세서 대상
        boolean hasPay() {
            return result.workMinutes() > 0 || result.weeklyHolidayMinutes().signum() > 0;
        }

        PayrollRowResponse toResponse() {
            return PayrollRowResponse.of(member.getId(), member.getUser().getName(), member.getStatus(),
                    profile.getDeductionType(), result);
        }
    }

    private record Context(YearMonth month, LocalDate from, LocalDate to, StorePaySettings settings,
                           List<HourlyWage> wages, MinimumWageTable minimumWages, Set<LocalDate> holidays,
                           SocialInsuranceRates insuranceRates,
                           boolean insuranceProvisional) {

        WageTable wagesOf(Long memberId) {
            return new WageTable(
                    wages.stream().filter(HourlyWage::isStoreDefault).map(Context::entry).toList(),
                    wages.stream().filter(w -> !w.isStoreDefault() && w.getMember().getId().equals(memberId))
                            .map(Context::entry).toList());
        }

        private static WageTable.Entry entry(HourlyWage wage) {
            return new WageTable.Entry(wage.getEffectiveFrom(), wage.getHourlyWage());
        }
    }
}
