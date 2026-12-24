package com.seungwon.hrreward.payroll.repository;

import com.seungwon.hrreward.payroll.domain.PublicHoliday;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PublicHolidayRepository extends JpaRepository<PublicHoliday, LocalDate> {

    List<PublicHoliday> findByHolidayDateBetween(LocalDate from, LocalDate to);

    long countByHolidayDateBetween(LocalDate from, LocalDate to);

    // 데이터가 있는 마지막 날 (연간 달력의 ▶ 끝 연도)
    Optional<PublicHoliday> findTopByOrderByHolidayDateDesc();
}
