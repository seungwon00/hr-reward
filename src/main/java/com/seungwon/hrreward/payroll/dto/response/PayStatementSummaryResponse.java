package com.seungwon.hrreward.payroll.dto.response;

import com.seungwon.hrreward.payroll.domain.PayrollStatement;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 사장님 명세서 목록 한 행. cancelled: 이 명세서를 만든 마감이 취소됐다 (직원에게는 보이지 않음) */
public record PayStatementSummaryResponse(Long statementId, Long closingId, Long memberId, String memberName,
                                          LocalDate payDate, LocalDateTime issuedAt, BigDecimal grossPay,
                                          BigDecimal totalDeduction, BigDecimal netPay, boolean estimated,
                                          boolean cancelled) {

    public static PayStatementSummaryResponse from(PayrollStatement s) {
        return new PayStatementSummaryResponse(s.getId(), s.getClosing().getId(), s.getMember().getId(),
                s.getMemberName(), s.getPayDate(), s.getIssuedAt(), s.getGrossPay(), s.getTotalDeduction(),
                s.getNetPay(), s.isEstimated(), s.isCancelled());
    }
}
