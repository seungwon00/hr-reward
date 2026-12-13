package com.seungwon.hrreward.reward.domain;

import com.seungwon.hrreward.closing.domain.AttendanceClosing;
import com.seungwon.hrreward.closing.domain.AttendanceClosingSummary;
import com.seungwon.hrreward.coupon.domain.Coupon;
import com.seungwon.hrreward.coupon.domain.CouponTemplate;
import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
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

import java.time.LocalDateTime;

/**
 * 보상 후보: 마감 × 규칙 × 직원 1건. 계산 시점의 규칙 조건과 쿠폰(이름·설명·유효 일수·장수)을 스냅샷한다.
 * 판정 근거는 불변인 마감 스냅샷(summary)이다.
 */
@Getter
@Entity
@Table(name = "reward_candidates")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RewardCandidate extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "closing_id", nullable = false, updatable = false)
    private AttendanceClosing closing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reward_rule_id", nullable = false, updatable = false)
    private RewardRule rule;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_member_id", nullable = false, updatable = false)
    private StoreMember member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "summary_id", nullable = false, updatable = false)
    private AttendanceClosingSummary summary;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RewardCandidateStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "rule_type", nullable = false, length = 30, updatable = false)
    private RewardRuleType ruleType;

    @Column(name = "rule_name", nullable = false, length = 30, updatable = false)
    private String ruleName;

    @Column(name = "min_schedule_count", updatable = false)
    private Integer minScheduleCount;

    @Column(name = "min_work_minutes", updatable = false)
    private Integer minWorkMinutes;

    @Column(name = "min_cover_count", updatable = false)
    private Integer minCoverCount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coupon_template_id", nullable = false, updatable = false)
    private CouponTemplate couponTemplate;

    @Column(name = "coupon_name", nullable = false, length = 30, updatable = false)
    private String couponName;

    @Column(name = "coupon_description", length = 200, updatable = false)
    private String couponDescription;

    @Column(name = "coupon_valid_days", nullable = false, updatable = false)
    private int couponValidDays;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    // 승인·제외한 사람. 시스템 제외(퇴사)면 null
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decided_by")
    private User decidedBy;

    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Column(name = "exclude_reason", length = 100)
    private String excludeReason;

    private RewardCandidate(AttendanceClosing closing, RewardRule rule, AttendanceClosingSummary summary) {
        this.store = closing.getStore();
        this.closing = closing;
        this.rule = rule;
        this.member = summary.getMember();
        this.summary = summary;
        this.status = RewardCandidateStatus.PENDING;
        this.ruleType = rule.getType();
        this.ruleName = rule.getName();
        this.minScheduleCount = rule.getMinScheduleCount();
        this.minWorkMinutes = rule.getMinWorkMinutes();
        this.minCoverCount = rule.getMinCoverCount();
        CouponTemplate template = rule.getCouponTemplate();
        this.couponTemplate = template;
        this.couponName = template.getName();
        this.couponDescription = template.getDescription();
        this.couponValidDays = template.getValidDays();
        this.quantity = rule.getQuantity();
    }

    /** 마감 스냅샷이 규칙 조건을 만족할 때만 만든다 */
    public static RewardCandidate of(AttendanceClosing closing, RewardRule rule, AttendanceClosingSummary summary) {
        if (!rule.condition().isMetBy(summary.toTally())) {
            throw new IllegalArgumentException("조건을 만족하지 않는 직원은 보상 후보가 아니다");
        }
        return new RewardCandidate(closing, rule, summary);
    }

    public RewardCondition condition() {
        return new RewardCondition(ruleType, minScheduleCount, minWorkMinutes, minCoverCount);
    }

    public Coupon.Snapshot couponSnapshot() {
        return new Coupon.Snapshot(couponName, couponDescription, couponValidDays);
    }

    public Coupon.RuleSource couponSource() {
        return new Coupon.RuleSource(closing.getId(), rule.getId(), id);
    }

    public void approve(User approvedBy, LocalDateTime now) {
        requireStatus(RewardCandidateStatus.PENDING);
        this.status = RewardCandidateStatus.APPROVED;
        this.decidedBy = approvedBy;
        this.decidedAt = now;
    }

    /** 사장님이 제외. 다시 포함할 수 있다 */
    public void exclude(User excludedBy, LocalDateTime now) {
        requireStatus(RewardCandidateStatus.PENDING);
        this.status = RewardCandidateStatus.EXCLUDED;
        this.decidedBy = excludedBy;
        this.decidedAt = now;
        this.excludeReason = null;
    }

    /** 시스템 제외 (승인 시점에 퇴사한 직원). 결정자 없음 */
    public void excludeBySystem(String reason, LocalDateTime now) {
        requireStatus(RewardCandidateStatus.PENDING);
        this.status = RewardCandidateStatus.EXCLUDED;
        this.decidedBy = null;
        this.decidedAt = now;
        this.excludeReason = reason;
    }

    public void include() {
        requireStatus(RewardCandidateStatus.EXCLUDED);
        this.status = RewardCandidateStatus.PENDING;
        this.decidedBy = null;
        this.decidedAt = null;
        this.excludeReason = null;
    }

    /** 마감 취소: 지급 전 후보는 무효 (지급된 후보가 있으면 마감을 취소할 수 없다) */
    public void voidByClosingCancel() {
        if (status == RewardCandidateStatus.PENDING || status == RewardCandidateStatus.EXCLUDED) {
            this.status = RewardCandidateStatus.VOIDED;
        }
    }

    private void requireStatus(RewardCandidateStatus required) {
        if (status != required) {
            throw new BusinessException(ErrorCode.REWARD_CANDIDATE_DECIDED);
        }
    }
}
