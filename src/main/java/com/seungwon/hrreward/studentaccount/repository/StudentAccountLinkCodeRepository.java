package com.seungwon.hrreward.studentaccount.repository;

import com.seungwon.hrreward.guardian.repository.LinkCodeTarget;
import com.seungwon.hrreward.studentaccount.domain.StudentAccountLinkCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StudentAccountLinkCodeRepository extends JpaRepository<StudentAccountLinkCode, Long> {

    // 코드 확인 1단계: 잠그지 않고 대상 학생만 찾는다 (잠금은 코드 발급과 같은 학생 행 → 코드 행 순서로)
    @Query("""
            select new com.seungwon.hrreward.guardian.repository.LinkCodeTarget(c.id, s.id, s.store.id)
            from StudentAccountLinkCode c join c.student s where c.codeHash = :codeHash
            """)
    Optional<LinkCodeTarget> findTargetByCodeHash(@Param("codeHash") String codeHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from StudentAccountLinkCode c where c.id = :id")
    Optional<StudentAccountLinkCode> findByIdForUpdate(@Param("id") Long id);

    // 학생의 미사용(쓰지도 폐기하지도 않은) 코드. 생성 컬럼 UNIQUE로 최대 1개
    @Query("""
            select c from StudentAccountLinkCode c
            where c.student.id = :studentId and c.usedAt is null and c.revokedAt is null
            """)
    Optional<StudentAccountLinkCode> findOpen(@Param("studentId") Long studentId);

    // 학생 파기 배치: 한 학생의 학생 연결 코드 전부
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from StudentAccountLinkCode x where x.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
