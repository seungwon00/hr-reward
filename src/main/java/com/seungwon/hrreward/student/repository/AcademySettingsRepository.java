package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.AcademySettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AcademySettingsRepository extends JpaRepository<AcademySettings, Long> {
}
