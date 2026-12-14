package com.seungwon.hrreward.payroll.repository;

import com.seungwon.hrreward.payroll.domain.MemberPayProfile;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberPayProfileRepository extends JpaRepository<MemberPayProfile, Long> {
}
