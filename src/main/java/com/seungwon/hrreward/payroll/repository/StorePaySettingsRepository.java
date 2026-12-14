package com.seungwon.hrreward.payroll.repository;

import com.seungwon.hrreward.payroll.domain.StorePaySettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StorePaySettingsRepository extends JpaRepository<StorePaySettings, Long> {
}
