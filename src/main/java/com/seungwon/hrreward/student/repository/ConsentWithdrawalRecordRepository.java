package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.ConsentWithdrawalRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConsentWithdrawalRecordRepository extends JpaRepository<ConsentWithdrawalRecord, Long> {
}
