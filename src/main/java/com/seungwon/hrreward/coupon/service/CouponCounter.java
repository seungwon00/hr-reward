package com.seungwon.hrreward.coupon.service;

import com.seungwon.hrreward.coupon.repository.CouponRepository;
import com.seungwon.hrreward.store.service.AvailableCouponCounter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/** store 도메인 포트의 구현. 저장소만 써서 StoreService와 빈 순환 의존이 생기지 않게 한다 */
@Component
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CouponCounter implements AvailableCouponCounter {

    private final CouponRepository couponRepository;
    private final Clock clock;

    @Override
    public Map<Long, Integer> countAvailable(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        return couponRepository.countAvailableByMember(memberIds, LocalDateTime.now(clock)).stream()
                .collect(Collectors.toMap(CouponRepository.MemberCount::getMemberId, c -> c.getCount().intValue()));
    }
}
