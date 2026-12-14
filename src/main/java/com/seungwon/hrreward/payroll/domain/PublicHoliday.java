package com.seungwon.hrreward.payroll.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/** 휴일 가산용 휴일 (플랫폼 표, 마이그레이션으로만 바뀐다) */
@Getter
@Entity
@Table(name = "public_holidays")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PublicHoliday {

    @Id
    @Column(name = "holiday_date")
    private LocalDate holidayDate;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 20)
    private HolidayKind kind;
}
