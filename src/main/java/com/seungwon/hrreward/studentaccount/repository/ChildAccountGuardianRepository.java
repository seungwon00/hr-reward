package com.seungwon.hrreward.studentaccount.repository;

import com.seungwon.hrreward.studentaccount.domain.ChildAccountGuardian;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ChildAccountGuardianRepository extends JpaRepository<ChildAccountGuardian, Long> {

    // 학생 파기 배치: 한 학생의 법정대리인 동의 기록 전부
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ChildAccountGuardian x where x.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
