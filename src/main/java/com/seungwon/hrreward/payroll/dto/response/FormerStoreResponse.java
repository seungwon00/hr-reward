package com.seungwon.hrreward.payroll.dto.response;

import com.seungwon.hrreward.payroll.repository.PayrollStatementRepository;
import com.seungwon.hrreward.store.domain.StoreType;

/** 퇴사한 매장 중 본인 확정 명세서가 있는 곳 (매장 선택 화면에서 "명세서 보기"만 노출). type: 화면 용어(매장/학원)용 */
public record FormerStoreResponse(Long storeId, String name, StoreType type, long statementCount) {

    public static FormerStoreResponse from(PayrollStatementRepository.FormerStore store) {
        return new FormerStoreResponse(store.getStoreId(), store.getStoreName(), store.getStoreType(),
                store.getStatementCount());
    }
}
