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
        Context context = context(storeId, month);
        Map<Long, List<WorkItemResponse>> byMember = attendanceService
                .getRecords(storeId, null, context.from(), context.to()).stream()
                .collect(Collectors.groupingBy(WorkItemResponse::memberId));
        Map<Long, MemberPayProfile> profiles = paySettingsService.findProfiles(byMember.keySet());
        List<PayrollRowResponse> rows = storeMemberService.findMembers(storeId, byMember.keySet()).stream()
                .sorted(Comparator.comparing(StoreMember::getId))
                .map(member -> row(context, member, profiles.get(member.getId()), byMember.get(member.getId())))
                .filter(PayrollService::hasPay)
                .toList();
        return new PayrollMonthResponse(month, context.settings().getWorkforceSize(), context.insuranceProvisional(),
                PayrollMonthResponse.Totals.of(rows), rows);
    }

    // 직원 본인 (매장이 공개를 끄면 403 Y004). 근무가 없어도 빈 행을 돌려준다
    public PayrollRowResponse getMine(Long storeId, Long userId, YearMonth month) {
        Context context = context(storeId, month);
        if (!context.settings().isPayrollVisibleToEmployees()) {
            throw new BusinessException(ErrorCode.PAYROLL_HIDDEN);
        }
        StoreMember member = storeMemberService.getActiveMemberOfUser(storeId, userId);
        List<WorkItemResponse> items = attendanceService.getRecords(storeId, member.getId(), context.from(), context.to());
        return row(context, member, paySettingsService.findProfile(member.getId()), items);
    }

    private PayrollRowResponse row(Context context, StoreMember member, MemberPayProfile profile,
                                   List<WorkItemResponse> items) {
        PayrollInputs.Converted converted = PayrollInputs.from(items, context.month());
        PayrollResult result = PayrollCalculator.calculate(new PayrollInput(context.month(), converted.worked(),
                converted.scheduled(), context.wagesOf(member.getId()), context.minimumWages(), context.holidays(),
                profile.getWeeklyHoliday(), context.settings().getWorkforceSize(), profile.getDeductionType(),
                context.insuranceRates(), employedUntil(member), converted.unscheduledMissingClockOuts()));
        return PayrollRowResponse.of(member.getId(), member.getUser().getName(), member.getStatus(),
                profile.getDeductionType(), result);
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

    private static boolean hasPay(PayrollRowResponse row) {
        return row.workMinutes() > 0 || row.weeklyHolidayMinutes().signum() > 0;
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
