package com.seungwon.hrreward.studentpoint.domain;

import com.seungwon.hrreward.coupon.domain.CouponIcon;
import com.seungwon.hrreward.coupon.domain.CouponIconConverter;
import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 학생 보상 규칙: metric을 threshold번 채울 때마다 points 적립 (예: 출석 10번마다 100점).
 * 지표·횟수·기간은 만든 뒤 바꾸지 않는다 — 바꾸면 이미 적립한 것과 맞지 않으므로 새 규칙을 만든다. 이름·점수는 바꿀 수 있다
 * (바꾼 점수는 앞으로의 적립에만). 삭제하지 않고 끈다: 끈 규칙은 더 적립하지 않지만 이미 적립한 것은 그대로다
 */
@Getter
@Entity
@Table(name = "student_reward_rules")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentRewardRule extends BaseTimeEntity {

    public static final int MAX_THRESHOLD = 1000;
    public static final int MAX_POINTS = 10000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    // 쿠폰 종류와 같은 허용 목록. 태블릿 "간식까지 N번"에 쓴다. null이면 기본 별 아이콘. 목록 밖 키는 null로 읽는다
    @Convert(converter = CouponIconConverter.class)
    @Column(name = "icon_key", length = 30)
    private CouponIcon icon;

    @Enumerated(EnumType.STRING)
    @Column(name = "metric", nullable = false, length = 30, updatable = false)
    private StudentRewardMetric metric;

    @Column(name = "threshold", nullable = false, updatable = false)
    private int threshold;

    @Enumerated(EnumType.STRING)
    @Column(name = "period", nullable = false, length = 10, updatable = false)
    private RulePeriod period;

    @Column(name = "points", nullable = false)
    private int points;

    @Column(name = "active", nullable = false)
    private boolean active;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false, updatable = false)
    private User createdBy;

    public static StudentRewardRule create(Store store, String name, StudentRewardMetric metric, int threshold,
                                           RulePeriod period, int points, User createdBy) {
        if (metric == StudentRewardMetric.PERFECT_MONTH) {
            // 개근은 달마다 한 번
            threshold = 1;
            period = RulePeriod.MONTH;
        }
        if (threshold < 1 || threshold > MAX_THRESHOLD) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "횟수는 1~" + MAX_THRESHOLD + "이어야 합니다.");
        }
        StudentRewardRule rule = new StudentRewardRule();
        rule.store = store;
        rule.metric = metric;
        rule.threshold = threshold;
        rule.period = period;
        rule.active = true;
        rule.createdBy = createdBy;
        rule.change(name, points);
        return rule;
    }

    public void change(String name, int points) {
        if (points < 1 || points > MAX_POINTS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "포인트는 1~" + MAX_POINTS + "점이어야 합니다.");
        }
        this.name = name.strip();
        this.points = points;
    }

    // null이면 아이콘을 지워 기본 아이콘으로
    public void changeIcon(CouponIcon icon) {
        this.icon = icon;
    }

    public void activate() {
        this.active = true;
    }

    public void deactivate() {
        this.active = false;
    }

    /** 이 횟수면 몇 번째 적립까지 받아야 하나 */
    public int awardsFor(int count) {
        return count / threshold;
    }

    /** 다음 적립까지 남은 횟수 (1 ~ threshold) */
    public int remainingAfter(int count) {
        return threshold - (count % threshold);
    }
}
