package com.seungwon.hrreward.payroll.repository;

import com.seungwon.hrreward.payroll.domain.SocialInsuranceRate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SocialInsuranceRateRepository extends JpaRepository<SocialInsuranceRate, Integer> {
}
