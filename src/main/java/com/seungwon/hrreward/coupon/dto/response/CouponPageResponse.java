package com.seungwon.hrreward.coupon.dto.response;

import java.util.List;

// 지급 내역 한 페이지 (page는 0부터)
public record CouponPageResponse(List<CouponResponse> items, int page, int size, long totalElements, int totalPages) {
}
