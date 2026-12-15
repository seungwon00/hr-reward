package com.seungwon.hrreward.coupon.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.student.domain.Student;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 지급된 매장 쿠폰 1장. 상태: ISSUED → USED | CANCELLED (둘 다 끝).
 * 만료는 저장하지 않는다: ISSUED이고 expiresAt 이후면 만료로 보고 사용·취소할 수 없다.
 * 이름·설명은 발급 시점 템플릿의 스냅샷이다.
 * 받는 사람은 매장 직원(member) 또는 학원 학생(student, 포인트 교환) 중 정확히 하나다.
 */
@Getter
@Entity
@Table(name = "coupons")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Coupon extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_id", nullable = false, updatable = false)
    private CouponTemplate template;

    // 직원이 받은 쿠폰. 학생 쿠폰이면 null
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "store_member_id", updatable = false)
    private StoreMember member;

    // 학생이 포인트로 바꾼 쿠폰. 직원 쿠폰이면 null
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", updatable = false)
    private Student student;

    @Column(name = "code", nullable = false, unique = true, length = 10, updatable = false)
    private String code;

    @Column(name = "name", nullable = false, length = 30, updatable = false)
    private String name;

    @Column(name = "description", length = 200, updatable = false)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20, updatable = false)
    private CouponSource source;

    @Column(name = "reason", length = 100, updatable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CouponStatus status;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "issued_by", nullable = false, updatable = false)
    private User issuedBy;

    @Column(name = "issued_at", nullable = false, updatable = false)
    private LocalDateTime issuedAt;

    // 이 시각부터 만료: 마지막 사용 가능일 다음 날 00:00 (서울)
    @Column(name = "expires_at", nullable = false, updatable = false)
    private LocalDateTime expiresAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "used_by")
    private User usedBy;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    // 시스템 취소(퇴사)면 null
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private User cancelledBy;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "cancel_reason", length = 100)
    private String cancelReason;

    // 규칙 지급(RULE)의 출처: 판정한 마감·규칙·승인된 후보. 수동 지급이면 모두 null.
    // reward 도메인이 coupon에 의존하므로 엔티티 연관 대신 id로 둔다 (DB에는 FK)
    @Column(name = "closing_id", updatable = false)
    private Long closingId;

    @Column(name = "reward_rule_id", updatable = false)
    private Long rewardRuleId;

    @Column(name = "reward_candidate_id", updatable = false)
    private Long rewardCandidateId;

    // 포인트 교환(EXCHANGE)으로 차감한 원장 행. 쿠폰을 취소하면 이 행을 되돌려 환불한다
    @Column(name = "ledger_id", updatable = false)
    private Long ledgerId;

    private Coupon(CouponTemplate template, StoreMember member, String code, CouponSource source, String reason,
                   User issuedBy, LocalDateTime now) {
        this(template, member, code, source, reason, issuedBy, now,
                new Snapshot(template.getName(), template.getDescription(), template.getValidDays()));
    }

    private Coupon(CouponTemplate template, StoreMember member, String code, CouponSource source, String reason,
                   User issuedBy, LocalDateTime now, Snapshot snapshot) {
        this.store = template.getStore();
        this.template = template;
        this.member = member;
        this.code = code;
        this.name = snapshot.name();
        this.description = snapshot.description();
        this.source = source;
        this.reason = reason;
        this.status = CouponStatus.ISSUED;
        this.issuedBy = issuedBy;
        this.issuedAt = now;
        this.expiresAt = expiresAt(now, snapshot.validDays());
    }

    /** 쿠폰 이름·설명·유효 일수. 수동 지급은 템플릿 현재 값, 규칙 지급은 보상 후보 계산 시점 값 */
    public record Snapshot(String name, String description, int validDays) {
    }

    /** 규칙 지급의 출처 */
    public record RuleSource(Long closingId, Long rewardRuleId, Long rewardCandidateId) {
    }

    /** 관리자 수동 지급(칭찬). 사유는 선택(비어 있으면 null). 중지된 템플릿은 지급할 수 없다 */
    public static Coupon issueManual(CouponTemplate template, StoreMember member, String code, String reason,
                                     User issuedBy, LocalDateTime now) {
        template.requireActive();
        return new Coupon(template, member, code, CouponSource.MANUAL, blankToNull(reason), issuedBy, now);
    }

    /**
     * 보상 규칙 지급. 이름·설명·유효 일수는 후보 계산 시점 스냅샷을 쓴다 — 계산 뒤 템플릿이 수정·중지돼도
     * 사장님이 검토한 그대로 지급한다. 지급자는 승인한 사장님
     */
    public static Coupon issueRule(CouponTemplate template, StoreMember member, String code, String reason,
                                   User approvedBy, LocalDateTime now, Snapshot snapshot, RuleSource ruleSource) {
        Coupon coupon = new Coupon(template, member, code, CouponSource.RULE, reason, approvedBy, now, snapshot);
        coupon.closingId = ruleSource.closingId();
        coupon.rewardRuleId = ruleSource.rewardRuleId();
        coupon.rewardCandidateId = ruleSource.rewardCandidateId();
        return coupon;
    }

    /**
     * 학원 학생의 포인트 교환. 원장·실장이 처리하고, 차감한 원장 행을 기록한다. 중지된 쿠폰 종류는 바꿀 수 없다
     */
    public static Coupon issueExchange(CouponTemplate template, Student student, String code, User issuedBy,
                                       LocalDateTime now, Long ledgerId) {
        template.requireActive();
        Coupon coupon = new Coupon(template, null, code, CouponSource.EXCHANGE, "포인트 교환", issuedBy, now);
        coupon.student = student;
        coupon.ledgerId = ledgerId;
        return coupon;
    }

    public boolean isExchange() {
        return source == CouponSource.EXCHANGE;
    }

    /**
     * 발급일 포함 validDays일 동안 쓸 수 있고, 마지막 날 다음 날 00:00부터 만료.
     * 예) 12/3 15:00에 7일짜리 → 12/9 23:59:59까지 사용 가능, 12/10 00:00 만료
     */
    public static LocalDateTime expiresAt(LocalDateTime issuedAt, int validDays) {
        return issuedAt.toLocalDate().plusDays(validDays).atStartOfDay();
    }

    /** 마지막으로 쓸 수 있는 날 */
    public LocalDate getLastValidDate() {
        return expiresAt.toLocalDate().minusDays(1);
    }

    public boolean isExpired(LocalDateTime now) {
        return status == CouponStatus.ISSUED && !now.isBefore(expiresAt);
    }

    public CouponView view(LocalDateTime now) {
        return switch (status) {
            case USED -> CouponView.USED;
            case CANCELLED -> CouponView.CANCELLED;
            case ISSUED -> isExpired(now) ? CouponView.EXPIRED : CouponView.AVAILABLE;
        };
    }

    /** 매장에서 사용 처리. 받은 사람 본인은 처리할 수 없다 (관리자가 자기 쿠폰을 직접 쓰지 못하게) */
    public void use(User processedBy, LocalDateTime now) {
        requireAvailable(now);
        if (member != null && member.getUser().getId().equals(processedBy.getId())) {
            throw new BusinessException(ErrorCode.COUPON_OWN_REDEMPTION);
        }
        this.status = CouponStatus.USED;
        this.usedBy = processedBy;
        this.usedAt = now;
    }

    /** 사용 전(만료 전) 쿠폰만 취소. 사유는 선택. cancelledBy가 null이면 시스템 취소(퇴사, 사유 "퇴사") */
    public void cancel(User cancelledBy, String reason, LocalDateTime now) {
        requireAvailable(now);
        this.status = CouponStatus.CANCELLED;
        this.cancelledBy = cancelledBy;
        this.cancelledAt = now;
        this.cancelReason = blankToNull(reason);
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private void requireAvailable(LocalDateTime now) {
        switch (view(now)) {
            case USED -> throw new BusinessException(ErrorCode.COUPON_ALREADY_USED);
            case CANCELLED -> throw new BusinessException(ErrorCode.COUPON_CANCELLED);
            case EXPIRED -> throw new BusinessException(ErrorCode.COUPON_EXPIRED);
            case AVAILABLE -> {
            }
        }
    }
}
