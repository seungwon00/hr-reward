package com.seungwon.hrreward.payroll.repository;

import com.seungwon.hrreward.payroll.domain.PublicHoliday;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface PublicHolidayRepository extends JpaRepository<PublicHoliday, LocalDate> {

    List<PublicHoliday> findByHolidayDateBetween(LocalDate from, LocalDate to);
}
