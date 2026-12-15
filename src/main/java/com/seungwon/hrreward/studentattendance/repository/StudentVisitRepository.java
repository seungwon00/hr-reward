package com.seungwon.hrreward.studentattendance.repository;

import com.seungwon.hrreward.studentattendance.domain.StudentVisit;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudentVisitRepository extends JpaRepository<StudentVisit, Long> {

    @Query("select v.student.id from StudentVisit v where v.id = :id and v.store.id = :storeId")
    Optional<Long> findStudentId(@Param("id") Long id, @Param("storeId") Long storeId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from StudentVisit v where v.id = :id and v.store.id = :storeId")
    Optional<StudentVisit> findByIdAndStoreIdForUpdate(@Param("id") Long id, @Param("storeId") Long storeId);

    // 학생의 열린 방문 (등원만 한 상태). 생성 컬럼 유니크로 최대 1개
    @Query("""
            select v from StudentVisit v
            where v.student.id = :studentId and v.checkOutAt is null and v.missedCheckOutAt is null and v.voidedAt is null
            """)
    Optional<StudentVisit> findOpen(@Param("studentId") Long studentId);

    // [from, to) 사이에 등원한 방문 (무효 포함, 화면에서 구분). 판정은 무효를 빼고 쓴다
    @Query("""
            select v from StudentVisit v
            where v.student.id in :studentIds and v.effectiveCheckInAt >= :from and v.effectiveCheckInAt < :to
            order by v.effectiveCheckInAt, v.id
            """)
    List<StudentVisit> findByStudentsBetween(@Param("studentIds") Collection<Long> studentIds,
                                             @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
