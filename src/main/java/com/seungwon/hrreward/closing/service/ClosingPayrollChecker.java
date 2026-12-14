package com.seungwon.hrreward.closing.service;

import java.time.YearMonth;
import java.util.List;

/**
 * 마감 전 급여 확인 포트. 구현은 payroll 도메인에 있다 (payroll → closing 방향으로만 의존).
 * 명세서 생성 자체는 payroll이 AttendanceClosedEvent를 받아 같은 트랜잭션에서 한다
 */
public interface ClosingPayrollChecker {

    /** 이 매장의 마감을 막아야 하는지: 시급을 쓰는 매장인데 5인 이상 여부를 고르지 않았다 (Y006) */
    boolean blocksClosing(Long storeId);

    /** 마감 화면에 보일 급여 경고 (막지 않음). 시급을 쓰지 않는 매장이면 빈 목록 */
    List<Warning> warnings(Long storeId, YearMonth month);

    /**
     * code: PayrollWarning 이름(WAGE_NOT_SET, BELOW_MINIMUM_WAGE, MISSING_CLOCK_OUT_ESTIMATED,
     * UNSCHEDULED_MISSING_CLOCK_OUT) 또는 매장 단위 WORKFORCE_SIZE_NOT_SET(blocking).
     * memberId·memberName은 매장 단위 경고면 null, count는 퇴근 누락 건수(그 외 null)
     */
    record Warning(String code, Long memberId, String memberName, Integer count, boolean blocking) {
    }
}
