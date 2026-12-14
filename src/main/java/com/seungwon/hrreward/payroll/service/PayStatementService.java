package com.seungwon.hrreward.payroll.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.payroll.domain.PayrollStatement;
import com.seungwon.hrreward.payroll.dto.response.FormerStoreResponse;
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
 * 확정 명세서는 법정 교부 대상이라 "직원에게 예상 급여 보여 주기"가 꺼져 있어도 본인에게 보이고,
 * 퇴사(LEFT)한 직원도 본인 명세서 목록·상세는 볼 수 있다 (사장님 권한은 지금 ACTIVE인 OWNER만).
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
        Viewer viewer = viewer(storeId, userId);
        PayrollStatement statement = statementRepository.findInStore(statementId, storeId)
                .filter(s -> viewer.owner() || (s.getMember().getId().equals(viewer.memberId()) && !s.isCancelled()))
                .orElseThrow(() -> new BusinessException(ErrorCode.PAY_STATEMENT_NOT_FOUND));
        return PayStatementResponse.from(statement);
    }

    // 본인 명세서 전부 (활성 마감, 최근 달 먼저). 퇴사한 직원도 볼 수 있다
    public List<PayStatementSummaryResponse> getMyStatements(Long storeId, Long userId) {
        return statementRepository.findActiveOfMember(viewer(storeId, userId).memberId()).stream()
                .map(PayStatementSummaryResponse::from)
                .toList();
    }

    // 퇴사한 매장 중 본인 명세서가 있는 곳
    public List<FormerStoreResponse> getFormerStores(Long userId) {
        return statementRepository.findFormerStoresWithStatements(userId).stream()
                .map(FormerStoreResponse::from)
                .toList();
    }

    // 지금 ACTIVE면 그 역할로, 아니면 퇴사한 본인 (본인 것만)
    private Viewer viewer(Long storeId, Long userId) {
        return storeMemberService.findActor(storeId, userId)
                .map(a -> new Viewer(a.memberId(), a.role() == StoreRole.OWNER))
                .orElseGet(() -> new Viewer(storeMemberService.getFormerMemberId(storeId, userId), false));
    }

    private record Viewer(Long memberId, boolean owner) {
    }

    public PayStatementResponse getMine(Long storeId, Long userId, YearMonth month) {
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        return statementRepository.findActiveOfMember(actor.memberId(), month.atDay(1))
                .map(PayStatementResponse::from)
                .orElseThrow(() -> new BusinessException(ErrorCode.PAY_STATEMENT_NOT_FOUND));
    }
}
