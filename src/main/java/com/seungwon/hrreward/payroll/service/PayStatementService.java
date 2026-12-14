package com.seungwon.hrreward.payroll.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.payroll.domain.PayrollStatement;
import com.seungwon.hrreward.payroll.dto.response.PayStatementResponse;
import com.seungwon.hrreward.payroll.dto.response.PayStatementSummaryResponse;
import com.seungwon.hrreward.payroll.repository.PayrollStatementRepository;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.service.StoreMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.util.List;

/**
 * 임금명세서 조회. 사장님은 매장 전 직원(취소된 마감의 명세서 포함), 그 밖의 구성원(매니저 포함)은 본인 것만.
 * 확정 명세서는 법정 교부 대상이라 "직원에게 예상 급여 보여 주기"가 꺼져 있어도 본인에게 보인다.
 * 본인 것이 아니거나 취소된 마감의 명세서는 직원에게 없는 것으로 답한다 (Y005)
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PayStatementService {

    private final PayrollStatementRepository statementRepository;
    private final StoreMemberService storeMemberService;

    public List<PayStatementSummaryResponse> getMonth(Long storeId, YearMonth month) {
        return statementRepository.findByStoreAndPeriod(storeId, month.atDay(1)).stream()
                .map(PayStatementSummaryResponse::from)
                .toList();
    }

    public PayStatementResponse get(Long storeId, Long userId, Long statementId) {
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        PayrollStatement statement = statementRepository.findInStore(statementId, storeId)
                .filter(s -> actor.role() == StoreRole.OWNER
                        || (s.getMember().getId().equals(actor.memberId()) && !s.isCancelled()))
                .orElseThrow(() -> new BusinessException(ErrorCode.PAY_STATEMENT_NOT_FOUND));
        return PayStatementResponse.from(statement);
    }

    public PayStatementResponse getMine(Long storeId, Long userId, YearMonth month) {
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        return statementRepository.findActiveOfMember(actor.memberId(), month.atDay(1))
                .map(PayStatementResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAY_STATEMENT_NOT_FOUND));
    }
}
