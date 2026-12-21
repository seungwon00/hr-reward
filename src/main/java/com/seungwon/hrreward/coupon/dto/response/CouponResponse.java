package com.seungwon.hrreward.coupon.dto.response;

import com.seungwon.hrreward.coupon.domain.Coupon;
import com.seungwon.hrreward.coupon.domain.CouponIcon;
import com.seungwon.hrreward.coupon.domain.CouponSource;
import com.seungwon.hrreward.coupon.domain.CouponView;
import com.seungwon.hrreward.user.domain.User;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/**
 * 쿠폰 1장. status는 조회 시점 기준(만료 판정 포함).
 * lastValidDate: 마지막으로 쓸 수 있는 날. daysLeft: 사용 가능일 때만, 오늘이 마지막 날이면 0.
 * cancelledByName이 null이고 cancelledAt이 있으면 시스템 취소(퇴사)
 */
public record CouponResponse(
        Long couponId,
        // 직원 쿠폰이면 member*, 학원 학생의 교환 쿠폰이면 student* (나머지는 null)
        Long memberId,
        String memberName,
        Long studentId,
        String studentName,
        // 쿠폰함에서 같은 종류·같은 만료일·같은 사유를 묶어 보여 줄 때 쓴다
        Long templateId,
        String code,
        String name,
        String description,
        // 스냅샷이 아니라 쿠폰 종류의 현재 아이콘 (null이면 기본)
        String iconKey,
        CouponSource source,
        String reason,
        CouponView status,
        LocalDateTime issuedAt,
        LocalDateTime expiresAt,
        LocalDate lastValidDate,
        Integer daysLeft,
        String issuedByName,
        LocalDateTime usedAt,
        String usedByName,
        LocalDateTime cancelledAt,
        String cancelledByName,
        String cancelReason
) {

    public static CouponResponse of(Coupon coupon, LocalDateTime now) {
        CouponView status = coupon.view(now);
        Integer daysLeft = status == CouponView.AVAILABLE
                ? (int) ChronoUnit.DAYS.between(now.toLocalDate(), coupon.getLastValidDate())
                : null;
        return new CouponResponse(
                coupon.getId(),
                coupon.getMember() == null ? null : coupon.getMember().getId(),
                coupon.getMember() == null ? null : coupon.getMember().getUser().getName(),
                coupon.getStudent() == null ? null : coupon.getStudent().getId(),
                coupon.getStudent() == null ? null : coupon.getStudent().getName(),
                coupon.getTemplate().getId(),
                coupon.getCode(),
                coupon.getName(),
                coupon.getDescription(),
                CouponIcon.keyOf(coupon.getTemplate().getIcon()),
                coupon.getSource(),
                coupon.getReason(),
                status,
                coupon.getIssuedAt(),
                coupon.getExpiresAt(),
                coupon.getLastValidDate(),
                daysLeft,
                coupon.getIssuedBy().getName(),
                coupon.getUsedAt(),
                nameOf(coupon.getUsedBy()),
                coupon.getCancelledAt(),
                nameOf(coupon.getCancelledBy()),
                coupon.getCancelReason());
    }

    private static String nameOf(User user) {
        return user != null ? user.getName() : null;
    }
}
