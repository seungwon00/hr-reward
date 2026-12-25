package com.seungwon.hrreward.studentattendance.repository;

import com.seungwon.hrreward.studentattendance.domain.StudentSessionMark;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface StudentSessionMarkRepository extends JpaRepository<StudentSessionMark, Long> {

    @Query("""
            select m from StudentSessionMark m
            where m.student.id = :studentId and m.classSchedule.id = :scheduleId and m.sessionDate = :date
            """)
    Optional<StudentSessionMark> findOne(@Param("studentId") Long studentId, @Param("scheduleId") Long scheduleId,
                                         @Param("date") LocalDate date);

    @Query("select m from StudentSessionMark m where m.id = :id and m.student.store.id = :storeId")
    Optional<StudentSessionMark> findByIdAndStoreId(@Param("id") Long id, @Param("storeId") Long storeId);

    @Query("""
            select m from StudentSessionMark m
            where m.student.id in :studentIds and m.sessionDate between :from and :to
            """)
    List<StudentSessionMark> findByStudentsBetween(@Param("studentIds") Collection<Long> studentIds,
                                                   @Param("from") LocalDate from, @Param("to") LocalDate to);

    // 학생 파기 배치: 한 학생의 회차 표시 전부
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from StudentSessionMark x where x.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
