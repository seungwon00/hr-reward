package com.seungwon.hrreward.store.service;

import java.util.Collection;
import java.util.Map;

/**
 * 직원별 사용 가능 쿠폰 수를 세는 포트 (매장 선택 화면 배지). 구현은 coupon 도메인에 있다.
 * coupon → store 방향으로만 의존하도록, store는 coupon 클래스를 직접 알지 않고 이 인터페이스만 쓴다.
 */
public interface AvailableCouponCounter {

    /** memberId → 사용 가능 쿠폰 수. 0장인 직원은 빠진다 */
    Map<Long, Integer> countAvailable(Collection<Long> memberIds);
}
