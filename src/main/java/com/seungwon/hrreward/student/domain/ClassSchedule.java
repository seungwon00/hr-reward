package com.seungwon.hrreward.student.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 반의 요일별 수업 시간. [validFrom, validTo] 동안 유효하다 (validTo 포함, null이면 계속).
 * 시간표를 바꿀 때는 이 행을 고치지 않고 끝내고(endBefore) 새 행을 더한다 → 지난 날짜의 판정이 바뀌지 않는다
 */
@Getter
@Entity
@Table(name = "class_schedules")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClassSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private AcademyClass academyClass;

    // 1 = 월요일 ... 7 = 일요일 (DayOfWeek.getValue)
    @Column(name = "day_of_week", nullable = false, updatable = false)
    private int dayOfWeek;

    @Column(name = "start_time", nullable = false, updatable = false)
    private LocalTime startTime;

    @Column(name = "end_time", nullable = false, updatable = false)
    private LocalTime endTime;

    @Column(name = "valid_from", nullable = false, updatable = false)
    private LocalDate validFrom;

    @Column(name = "valid_to")
    private LocalDate validTo;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private ClassSchedule(AcademyClass academyClass, ClassSlot slot, LocalDate validFrom) {
        this.academyClass = academyClass;
        this.dayOfWeek = slot.dayOfWeek().getValue();
        this.startTime = slot.startTime();
        this.endTime = slot.endTime();
        this.validFrom = validFrom;
    }

    public static ClassSchedule create(AcademyClass academyClass, ClassSlot slot, LocalDate validFrom) {
        return new ClassSchedule(academyClass, slot, validFrom);
    }

    // date 전날까지만 유효하게 끝낸다. 이미 그 전에 끝났으면 그대로
    public void endBefore(LocalDate date) {
        LocalDate last = date.minusDays(1);
        if (validTo == null || validTo.isAfter(last)) {
            this.validTo = last;
        }
    }

    // date에 아직 시작하지 않은(미래) 행: 끝낼 게 아니라 지운다
    public boolean startsOnOrAfter(LocalDate date) {
        return !validFrom.isBefore(date);
    }

    public boolean isValidOn(LocalDate date) {
        return !validFrom.isAfter(date) && (validTo == null || !validTo.isBefore(date));
    }

    public DayOfWeek day() {
        return DayOfWeek.of(dayOfWeek);
    }
}
