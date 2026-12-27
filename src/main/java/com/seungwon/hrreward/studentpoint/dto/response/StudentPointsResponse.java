package com.seungwon.hrreward.studentpoint.dto.response;

import com.seungwon.hrreward.coupon.dto.response.CouponResponse;

import java.util.List;

/**
 * 학생 한 명의 포인트: 잔액(음수일 수 있다), 규칙별 진행, 다음 목표 교환 상품(없으면 null), 최근 내역(100줄), 교환 쿠폰
 */
public record StudentPointsResponse(Long studentId, String name, int balance, List<RuleProgress> progress,
                                    NextItem nextItem,
                                    List<LedgerEntryResponse> ledger, List<CouponResponse> coupons) {
}
