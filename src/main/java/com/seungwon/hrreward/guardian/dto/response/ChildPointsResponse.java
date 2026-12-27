package com.seungwon.hrreward.guardian.dto.response;

import com.seungwon.hrreward.studentpoint.domain.LedgerType;
import com.seungwon.hrreward.studentpoint.dto.response.NextItem;
import com.seungwon.hrreward.studentpoint.dto.response.RuleProgress;
import com.seungwon.hrreward.studentpoint.dto.response.StudentPointsResponse;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 보호자가 보는 자녀 포인트: 잔액, 규칙별 진행, 다음 목표 교환 상품(없으면 null), 최근 내역
 * @param ledger 최근 내역 (최근 것부터). 메모는 적립 이름이나 원장이 적은 지급·차감 사유
 */
public record ChildPointsResponse(Long studentId, String name, int balance, List<RuleProgress> progress,
                                  NextItem nextItem, List<Entry> ledger) {

    public record Entry(int amount, LedgerType type, String memo, boolean reversed, LocalDateTime createdAt) {
    }

    public static ChildPointsResponse from(StudentPointsResponse r) {
        return new ChildPointsResponse(r.studentId(), r.name(), r.balance(), r.progress(), r.nextItem(),
                r.ledger().stream().map(e -> new Entry(e.amount(), e.type(), e.memo(), e.reversed(), e.createdAt()))
                        .toList());
    }
}
