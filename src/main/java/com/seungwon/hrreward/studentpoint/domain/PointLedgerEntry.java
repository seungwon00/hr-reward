package com.seungwon.hrreward.studentpoint.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.student.domain.Student;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * 포인트 원장 행 (삽입만, 설계 academy.md 3.5). 잔액 = 학생의 모든 행 합계 (students.point_balance에 함께 반영).
 * 되돌릴 때는 지우지 않고 반대 금액의 REVERSAL 행을 더한다 (같은 행은 한 번만 되돌릴 수 있다: DB 유니크)
 */
@Getter
@Entity
@Table(name = "student_point_ledger")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PointLedgerEntry {

    public static final int MAX_MANUAL_AMOUNT = 100_000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "store_id", nullable = false, updatable = false)
    private Long storeId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Column(name = "amount", nullable = false, updatable = false)
    private int amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private LedgerType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rule_id", updatable = false)
    private StudentRewardRule rule;

    @Column(name = "period_key", length = 10, updatable = false)
    private String periodKey;

    @Column(name = "award_seq", updatable = false)
    private Integer awardSeq;

    @Column(name = "award_key", length = 60, updatable = false)
    private String awardKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "ref_type", length = 20, updatable = false)
    private LedgerRefType refType;

    @Column(name = "ref_id", updatable = false)
    private Long refId;

    @Column(name = "memo", length = 100, updatable = false)
    private String memo;

    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    // 취소 행이 가리키는 원장 행 (DB가 계산, 유니크)
    @Column(name = "reversed_ledger_id", insertable = false, updatable = false)
    private Long reversedLedgerId;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private PointLedgerEntry(Student student, int amount, LedgerType type) {
        this.storeId = student.getStore().getId();
        this.student = student;
        this.amount = amount;
        this.type = type;
    }

    /**
     * 규칙 적립. awardKey = {규칙}:{기간}:{몇 번째}, 같은 적립이 취소된 뒤 다시 채워지면 #2, #3 (attempt)
     */
    public static PointLedgerEntry earnRule(Student student, StudentRewardRule rule, String periodKey, int seq,
                                            int attempt, LedgerRefType refType, Long refId) {
        PointLedgerEntry entry = new PointLedgerEntry(student, rule.getPoints(), LedgerType.EARN_RULE);
        entry.rule = rule;
        entry.periodKey = periodKey;
        entry.awardSeq = seq;
        entry.awardKey = rule.getId() + ":" + periodKey + ":" + seq + (attempt > 1 ? "#" + attempt : "");
        entry.refType = refId == null ? null : refType;
        entry.refId = refId;
        entry.memo = rule.getName();
        return entry;
    }

    /** 원장·실장 수동 지급(+)·차감(−). 사유 필수 */
    public static PointLedgerEntry manual(Student student, int amount, String memo, Long userId) {
        if (amount == 0 || Math.abs(amount) > MAX_MANUAL_AMOUNT) {
            throw new BusinessException(ErrorCode.INVALID_INPUT,
                    "포인트는 0이 아니고 ±" + MAX_MANUAL_AMOUNT + "점 안이어야 합니다.");
        }
        if (memo == null || memo.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "사유를 입력해 주세요.");
        }
        PointLedgerEntry entry = new PointLedgerEntry(student, amount, amount > 0 ? LedgerType.EARN_MANUAL : LedgerType.ADJUST);
        entry.memo = memo.strip();
        entry.createdBy = userId;
        return entry;
    }

    /** 교환: 상품 가격만큼 차감. 잔액이 모자라면(음수 포함) B001 */
    public static PointLedgerEntry spendExchange(Student student, PointExchangeItem item, Long userId) {
        if (student.getPointBalance() < item.getPrice()) {
            throw new BusinessException(ErrorCode.INSUFFICIENT_POINTS);
        }
        PointLedgerEntry entry = new PointLedgerEntry(student, -item.getPrice(), LedgerType.SPEND_EXCHANGE);
        entry.refType = LedgerRefType.EXCHANGE_ITEM;
        entry.refId = item.getId();
        entry.memo = item.getTemplate().getName();
        entry.createdBy = userId;
        return entry;
    }

    /** 이 행을 되돌리는 행 (반대 금액) */
    public PointLedgerEntry reverse(String memo, Long userId) {
        PointLedgerEntry entry = new PointLedgerEntry(student, -amount, LedgerType.REVERSAL);
        entry.refType = LedgerRefType.LEDGER;
        entry.refId = id;
        entry.memo = memo;
        entry.createdBy = userId;
        return entry;
    }
}
