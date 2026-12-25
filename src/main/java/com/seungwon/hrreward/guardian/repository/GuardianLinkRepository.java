package com.seungwon.hrreward.guardian.repository;

import com.seungwon.hrreward.guardian.domain.GuardianLink;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface GuardianLinkRepository extends JpaRepository<GuardianLink, Long> {

    // 이 보호자의 활성 연결 (학생·학원 함께, 연결한 순)
    @Query("""
            select l from GuardianLink l join fetch l.student s join fetch s.store
            where l.user.id = :userId and l.status = com.seungwon.hrreward.guardian.domain.GuardianLinkStatus.ACTIVE
            order by l.linkedAt, l.id
            """)
    List<GuardianLink> findActiveByUser(@Param("userId") Long userId);

    @Query("""
            select l from GuardianLink l join fetch l.student s join fetch s.store
            where l.user.id = :userId and s.id = :studentId
              and l.status = com.seungwon.hrreward.guardian.domain.GuardianLinkStatus.ACTIVE
            """)
    Optional<GuardianLink> findActive(@Param("studentId") Long studentId, @Param("userId") Long userId);

    // 학생의 활성 연결 (보호자 계정 함께, 연결한 순)
    @Query("""
            select l from GuardianLink l join fetch l.user
            where l.student.id = :studentId and l.status = com.seungwon.hrreward.guardian.domain.GuardianLinkStatus.ACTIVE
            order by l.linkedAt, l.id
            """)
    List<GuardianLink> findActiveByStudent(@Param("studentId") Long studentId);

    Optional<GuardianLink> findByIdAndStudentId(Long id, Long studentId);

    // 학생 파기 배치: 한 학생의 보호자 연결 전부 (해제한 것 포함)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from GuardianLink x where x.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
