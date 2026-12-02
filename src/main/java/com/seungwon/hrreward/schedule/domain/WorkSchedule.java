package com.seungwon.hrreward.schedule.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 날짜별 근무 한 건. 시각은 Asia/Seoul 로컬 시각이고, 종료가 다음 날이면 자정을 넘는 야간 근무다.
 * 근무는 시작한 날에 속한다 (월 22:00 ~ 화 06:00 → 월요일 근무).
 */
@Getter
@Entity
@Table(name = "work_schedules")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WorkSchedule extends BaseTimeEntity {

    static final Duration MAX_LENGTH = Duration.ofHours(24);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false)
    private Store store;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_member_id", nullable = false)
    private StoreMember member;

    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false)
    private LocalDateTime endAt;

    private WorkSchedule(StoreMember member, LocalDateTime startAt, LocalDateTime endAt) {
        validateRange(startAt, endAt);
        this.store = member.getStore();
        this.member = member;
        this.startAt = startAt;
        this.endAt = endAt;
    }

    public static WorkSchedule create(StoreMember member, LocalDateTime startAt, LocalDateTime endAt) {
        return new WorkSchedule(member, startAt, endAt);
    }

    public void reschedule(LocalDateTime startAt, LocalDateTime endAt) {
        validateRange(startAt, endAt);
        this.startAt = startAt;
        this.endAt = endAt;
    }

    // "지난주 복사": 같은 직원, 같은 시각으로 days일 뒤
    public WorkSchedule copyAfterDays(int days) {
        return new WorkSchedule(member, startAt.plusDays(days), endAt.plusDays(days));
    }

    // 종료는 시작 이후, 최대 24시간, 분 단위(초·나노초 0)
    private static void validateRange(LocalDateTime startAt, LocalDateTime endAt) {
        if (!endAt.isAfter(startAt)
                || Duration.between(startAt, endAt).compareTo(MAX_LENGTH) > 0
                || !isWholeMinute(startAt) || !isWholeMinute(endAt)) {
            throw new BusinessException(ErrorCode.SCHEDULE_INVALID_RANGE);
        }
    }

    private static boolean isWholeMinute(LocalDateTime time) {
        return time.getSecond() == 0 && time.getNano() == 0;
    }
}
