package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 학원 설정 (학원당 1행). 행이 없으면 기본값으로 보고, 처음 바꿀 때 만든다
 */
@Getter
@Entity
@Table(name = "academy_settings")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AcademySettings extends BaseTimeEntity {

    public static final int MAX_GRACE_MINUTES = 30;
    public static final int MIN_RETENTION_DAYS = 30;
    public static final int MAX_RETENTION_DAYS = 1825;
    /** 활성 학생이 이보다 많으면 6자리 PIN을 권한다 (4자리는 무작위 추측에 걸리기 쉬워진다) */
    public static final int SIX_DIGIT_PIN_RECOMMEND_OVER = 50;

    @Id
    @Column(name = "store_id")
    private Long storeId;

    @Column(name = "student_late_grace_minutes", nullable = false)
    private int studentLateGraceMinutes = 5;

    @Column(name = "student_early_leave_grace_minutes", nullable = false)
    private int studentEarlyLeaveGraceMinutes = 5;

    // 새로 발급하는 PIN의 길이. 바꿔도 이미 발급한 PIN은 그대로 쓴다
    @Column(name = "pin_length", nullable = false)
    private int pinLength = 4;

    @Column(name = "kiosk_show_points", nullable = false)
    private boolean kioskShowPoints = true;

    @Column(name = "retention_days_after_leave", nullable = false)
    private int retentionDaysAfterLeave = 365;

    private AcademySettings(Long storeId) {
        this.storeId = storeId;
    }

    public static AcademySettings defaults(Long storeId) {
        return new AcademySettings(storeId);
    }

    public void change(int lateGrace, int earlyLeaveGrace, int pinLength, boolean kioskShowPoints, int retentionDays) {
        if (!inRange(lateGrace, 0, MAX_GRACE_MINUTES) || !inRange(earlyLeaveGrace, 0, MAX_GRACE_MINUTES)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "지각·조퇴 허용 시간은 0~" + MAX_GRACE_MINUTES + "분이어야 합니다.");
        }
        if (pinLength != 4 && pinLength != 6) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "PIN은 4자리 또는 6자리여야 합니다.");
        }
        if (!inRange(retentionDays, MIN_RETENTION_DAYS, MAX_RETENTION_DAYS)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT,
                    "퇴원 후 보관 기간은 " + MIN_RETENTION_DAYS + "~" + MAX_RETENTION_DAYS + "일이어야 합니다.");
        }
        this.studentLateGraceMinutes = lateGrace;
        this.studentEarlyLeaveGraceMinutes = earlyLeaveGrace;
        this.pinLength = pinLength;
        this.kioskShowPoints = kioskShowPoints;
        this.retentionDaysAfterLeave = retentionDays;
    }

    public boolean recommendsSixDigitPin(long activeStudentCount) {
        return pinLength == 4 && activeStudentCount > SIX_DIGIT_PIN_RECOMMEND_OVER;
    }

    private static boolean inRange(int value, int min, int max) {
        return value >= min && value <= max;
    }
}
