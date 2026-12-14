package com.seungwon.hrreward.payroll.repository;

import com.seungwon.hrreward.payroll.domain.MinimumWage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MinimumWageRepository extends JpaRepository<MinimumWage, Integer> {
}
