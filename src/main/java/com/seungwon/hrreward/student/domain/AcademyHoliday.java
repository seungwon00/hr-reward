package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.store.domain.Store;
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

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 휴원(반 없음 = 학원 전체)·휴강(특정 반). 그날은 수업 회차가 없어 결석으로 보지 않는다
 */
@Getter
@Entity
@Table(name = "academy_holidays")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AcademyHoliday {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @Column(name = "holiday_date", nullable = false, updatable = false)
    private LocalDate holidayDate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "class_id", updatable = false)
    private AcademyClass academyClass;

    @Column(name = "reason", length = 50, updatable = false)
    private String reason;

    // 같은 날·같은 대상 중복 금지용 생성 컬럼 (반 없음 = 0)
    @Column(name = "class_key", insertable = false, updatable = false)
    private Long classKey;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private AcademyHoliday(Store store, LocalDate holidayDate, AcademyClass academyClass, String reason) {
        this.store = store;
        this.holidayDate = holidayDate;
        this.academyClass = academyClass;
        this.reason = reason == null || reason.isBlank() ? null : reason.strip();
    }

    public static AcademyHoliday create(Store store, LocalDate date, AcademyClass academyClass, String reason) {
        return new AcademyHoliday(store, date, academyClass, reason);
    }
}
