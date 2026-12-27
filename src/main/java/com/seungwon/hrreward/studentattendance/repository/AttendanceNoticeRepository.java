package com.seungwon.hrreward.studentattendance.repository;

import com.seungwon.hrreward.studentattendance.domain.AttendanceNotice;
import com.seungwon.hrreward.studentattendance.domain.AttendanceNoticeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AttendanceNoticeRepository extends JpaRepository<AttendanceNotice, Long> {

    @Query("select n from AttendanceNotice n where n.id = :id and n.storeId = :storeId")
    Optional<AttendanceNotice> findByIdAndStoreId(@Param("id") Long id, @Param("storeId") Long storeId);

    /** 잠그기 전에 학생 행부터 잠그려고 학생 id만 먼저 읽는다 */
    @Query("select n.student.id from AttendanceNotice n where n.id = :id and n.storeId = :storeId")
    Optional<Long> findStudentId(@Param("id") Long id, @Param("storeId") Long storeId);

    @Query("select n from AttendanceNotice n where n.id = :id and n.student.id = :studentId")
    Optional<AttendanceNotice> findByIdAndStudentId(@Param("id") Long id, @Param("studentId") Long studentId);

    @Query("""
            select count(n) > 0 from AttendanceNotice n
            where n.student.id = :studentId and n.noticeDate = :date and n.type = :type
              and n.status = com.seungwon.hrreward.studentattendance.domain.AttendanceNoticeStatus.PENDING
            """)
    boolean existsPending(@Param("studentId") Long studentId, @Param("date") LocalDate date,
                          @Param("type") AttendanceNoticeType type);

    /** 그날 학원의 연락 (학생 이름까지 한 번에) */
    @Query("""
            select n from AttendanceNotice n join fetch n.student
            where n.storeId = :storeId and n.noticeDate = :date
            order by n.createdAt, n.id
            """)
    List<AttendanceNotice> findByStoreAndDate(@Param("storeId") Long storeId, @Param("date") LocalDate date);

    /** 한 학생의 연락 중 날짜가 from 이후인 것 (최근 날짜부터) */
    @Query("""
            select n from AttendanceNotice n join fetch n.student
            where n.student.id = :studentId and n.noticeDate >= :from
            order by n.noticeDate desc, n.createdAt desc, n.id desc
            """)
    List<AttendanceNotice> findOfStudentFrom(@Param("studentId") Long studentId, @Param("from") LocalDate from);

    /** 보호자 피드: after 뒤에 처리된(확인·반려) 연락, (처리 시각, id)가 (before, beforeId)보다 앞 */
    @Query("""
            select n from AttendanceNotice n
            where n.student.id = :studentId and n.decidedAt > :after
              and (n.decidedAt < :before or (n.decidedAt = :before and n.id < :beforeId))
            order by n.decidedAt desc, n.id desc
            """)
    List<AttendanceNotice> findDecidedBetween(@Param("studentId") Long studentId, @Param("after") LocalDateTime after,
                                              @Param("before") LocalDateTime before, @Param("beforeId") Long beforeId,
                                              Pageable pageable);

    @Query("select count(n) from AttendanceNotice n where n.student.id = :studentId and n.decidedAt > :after")
    long countDecidedAfter(@Param("studentId") Long studentId, @Param("after") LocalDateTime after);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from AttendanceNotice n where n.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
