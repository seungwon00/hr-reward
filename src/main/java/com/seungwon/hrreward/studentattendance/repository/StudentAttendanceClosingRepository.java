package com.seungwon.hrreward.studentattendance.repository;

import com.seungwon.hrreward.studentattendance.domain.StudentAttendanceClosing;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface StudentAttendanceClosingRepository extends JpaRepository<StudentAttendanceClosing, Long> {

    @Query("""
            select c from StudentAttendanceClosing c join fetch c.closedBy left join fetch c.cancelledBy
            where c.store.id = :storeId and c.periodStart = :periodStart and c.cancelledAt is null
            """)
    Optional<StudentAttendanceClosing> findActive(@Param("storeId") Long storeId,
                                                  @Param("periodStart") LocalDate periodStart);

    /**
     * 그 날짜를 덮는 활성 마감. 잠금 읽기라 방금 커밋된 마감도 본다 (학생 행 락 뒤에 불러 마감과 수정을 직렬화한다)
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
            select c from StudentAttendanceClosing c
            where c.store.id = :storeId and c.cancelledAt is null and c.periodStart <= :date and c.periodEnd >= :date
            """)
    List<StudentAttendanceClosing> findActiveCoveringForShare(@Param("storeId") Long storeId,
                                                              @Param("date") LocalDate date);

    @Query("""
            select c from StudentAttendanceClosing c join fetch c.closedBy left join fetch c.cancelledBy
            where c.store.id = :storeId
            order by c.periodStart desc, c.id desc
            """)
    List<StudentAttendanceClosing> findByStore(@Param("storeId") Long storeId);
}
