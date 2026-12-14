package com.seungwon.hrreward.payroll.service;

import com.seungwon.hrreward.closing.domain.AttendanceClosedEvent;
import com.seungwon.hrreward.closing.domain.AttendanceClosing;
import com.seungwon.hrreward.closing.service.AttendanceClosingService;
import com.seungwon.hrreward.closing.service.ClosingPayrollChecker;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.payroll.domain.PayrollStatement;
import com.seungwon.hrreward.payroll.domain.PayrollWarning;
import com.seungwon.hrreward.payroll.domain.StorePaySettings;
import com.seungwon.hrreward.payroll.repository.PayrollStatementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * 월 마감과 급여 연결 (설계 5장 "마감 연결").
 * - 마감 전: 시급을 쓰는 매장인데 5인 이상 여부를 고르지 않았으면 마감을 막고(Y006), 그 밖의 문제는 경고만
 * - 마감 때: AttendanceClosedEvent를 같은 트랜잭션에서 받아 직원별 명세서를 저장 (실패하면 마감도 롤백)
 * - 마감 취소: 할 일 없음. 명세서는 남고 마감 행의 취소 여부로 "취소된 명세서"가 된다. 재마감하면 새 명세서
 * 시급 행이 하나도 없는 매장은 급여 기능을 쓰지 않는 것으로 보고 아무것도 하지 않는다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PayrollClosingService implements ClosingPayrollChecker {

    private final PayrollService payrollService;
    private final PaySettingsService paySettingsService;
    private final HourlyWageService hourlyWageService;
    private final AttendanceClosingService closingService;
    private final PayrollStatementRepository statementRepository;

    @Override
    public boolean blocksClosing(Long storeId) {
        return hourlyWageService.usesWages(storeId) && paySettingsService.findSettings(storeId).getWorkforceSize() == null;
    }

    @Override
    public List<Warning> warnings(Long storeId, YearMonth month) {
        if (!hourlyWageService.usesWages(storeId)) {
            return List.of();
        }
        List<Warning> warnings = new ArrayList<>();
        if (paySettingsService.findSettings(storeId).getWorkforceSize() == null) {
            warnings.add(new Warning(PayrollWarning.WORKFORCE_SIZE_NOT_SET.name(), null, null, null, true));
        }
        for (PayrollService.MemberPayroll m : payrollService.calculateMonth(storeId, month).members()) {
            Long id = m.member().getId();
            String name = m.member().getUser().getName();
            if (m.estimatedShifts() > 0) {
                warnings.add(new Warning(PayrollWarning.MISSING_CLOCK_OUT_ESTIMATED.name(), id, name,
                        m.estimatedShifts(), false));
            }
            if (m.unscheduledMissing() > 0) {
                warnings.add(new Warning(PayrollWarning.UNSCHEDULED_MISSING_CLOCK_OUT.name(), id, name,
                        m.unscheduledMissing(), false));
            }
            if (!m.hasPay()) {
                continue;
            }
            // 시급이 없는 직원은 명세서를 만들지 않는다 (설계 결정 13)
            if (m.result().warnings().contains(PayrollWarning.WAGE_NOT_SET)) {
                warnings.add(new Warning(PayrollWarning.WAGE_NOT_SET.name(), id, name, null, false));
            }
            if (m.result().warnings().contains(PayrollWarning.BELOW_MINIMUM_WAGE)) {
                warnings.add(new Warning(PayrollWarning.BELOW_MINIMUM_WAGE.name(), id, name, null, false));
            }
        }
        return warnings;
    }

    /** 근무나 주휴가 있고 금액이 계산된 직원마다 명세서 1건 (계산 방법 줄 포함) */
    @EventListener
    @Transactional
    public void issueOnClosed(AttendanceClosedEvent event) {
        if (!hourlyWageService.usesWages(event.storeId())) {
            return;
        }
        StorePaySettings settings = paySettingsService.findSettings(event.storeId());
        if (settings.getWorkforceSize() == null) {
            // 마감 서비스가 먼저 막지만, 규모 없이 가산을 확정하지 않도록 한 번 더 막는다
            throw new BusinessException(ErrorCode.WORKFORCE_SIZE_NOT_SET);
        }
        AttendanceClosing closing = closingService.getActiveClosing(event.storeId(), event.month());
        PayrollService.MonthPayroll payroll = payrollService.calculateMonth(event.storeId(), event.month());
        List<PayrollStatement> statements = payroll.members().stream()
                .filter(PayrollService.MemberPayroll::hasPay)
                .filter(m -> m.result().amounts() != null)
                .map(m -> PayrollStatement.issue(closing, m.member(), settings.payDateOf(event.month()),
                        settings.getWorkforceSize(), m.profile().getDeductionType(), payroll.insuranceProvisional(),
                        m.result()))
                .toList();
        statementRepository.saveAll(statements);
    }
}
