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
import java.util.Objects;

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

    // 근무 중 휴게시간(분). 법정 최소(근로기준법 제54조) 미만이어도 저장은 허용하고 경고는 화면에서 한다
    @Column(name = "break_minutes", nullable = false)
    private int breakMinutes;

    private WorkSchedule(StoreMember member, LocalDateTime startAt, LocalDateTime endAt, int breakMinutes) {
        validate(startAt, endAt, breakMinutes);
        this.store = member.getStore();
        this.member = member;
        this.startAt = startAt;
        this.endAt = endAt;
        this.breakMinutes = breakMinutes;
    }

    public static WorkSchedule create(StoreMember member, LocalDateTime startAt, LocalDateTime endAt, int breakMinutes) {
        return new WorkSchedule(member, startAt, endAt, breakMinutes);
    }

    public void reschedule(LocalDateTime startAt, LocalDateTime endAt, int breakMinutes) {
        validate(startAt, endAt, breakMinutes);
        this.startAt = startAt;
        this.endAt = endAt;
        this.breakMinutes = breakMinutes;
    }

    // "지난주 복사": 같은 시각·휴게시간으로 days일 뒤, assignee에게 (대타로 받은 근무는 원래 담당자에게 복사한다)
    public WorkSchedule copyAfterDays(int days, StoreMember assignee) {
        requireSameStore(assignee);
        return new WorkSchedule(assignee, startAt.plusDays(days), endAt.plusDays(days), breakMinutes);
    }

    // 대타 확정·되돌리기: 담당자만 바뀌고 시간은 그대로다
    public void reassignTo(StoreMember assignee) {
        requireSameStore(assignee);
        this.member = assignee;
    }

    private void requireSameStore(StoreMember assignee) {
        if (!Objects.equals(assignee.getStore().getId(), store.getId())) {
            throw new IllegalArgumentException("다른 곳 소속 직원에게 일정을 줄 수 없습니다.");
        }
    }

    // 실근무 시간(분) = 근무 길이 - 휴게시간
    public long workMinutes() {
        return Duration.between(startAt, endAt).toMinutes() - breakMinutes;
    }

    private static void validate(LocalDateTime startAt, LocalDateTime endAt, int breakMinutes) {
        validateRange(startAt, endAt);
        // 휴게시간은 0 이상, 근무 길이보다 짧아야 한다
        if (breakMinutes < 0 || breakMinutes >= Duration.between(startAt, endAt).toMinutes()) {
            throw new BusinessException(ErrorCode.SCHEDULE_INVALID_BREAK);
        }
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
