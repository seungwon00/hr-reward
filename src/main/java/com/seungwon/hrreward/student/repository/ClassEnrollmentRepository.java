package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.ClassEnrollment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ClassEnrollmentRepository extends JpaRepository<ClassEnrollment, Long> {

    @Query("""
            select e from ClassEnrollment e
            where e.academyClass.id = :classId and e.student.id = :studentId and e.endDate is null
            """)
    Optional<ClassEnrollment> findOngoing(@Param("classId") Long classId, @Param("studentId") Long studentId);

    @Query("""
            select e from ClassEnrollment e join fetch e.academyClass
            where e.student.id in :studentIds and e.endDate is null
            order by e.academyClass.name
            """)
    List<ClassEnrollment> findOngoingByStudents(@Param("studentIds") Collection<Long> studentIds);

    @Query("""
            select e from ClassEnrollment e join fetch e.student
            where e.academyClass.id in :classIds and e.endDate is null
            order by e.student.name, e.student.id
            """)
    List<ClassEnrollment> findOngoingByClasses(@Param("classIds") Collection<Long> classIds);

    // 한 학생이 [from, to] 중 하루라도 수강한 기록
    @Query("""
            select e from ClassEnrollment e join fetch e.academyClass
            where e.student.id = :studentId and e.startDate <= :to and (e.endDate is null or e.endDate >= :from)
            """)
    List<ClassEnrollment> findByStudentBetween(@Param("studentId") Long studentId, @Param("from") LocalDate from,
                                               @Param("to") LocalDate to);

    // [from, to] 중 하루라도 이 학원 반을 수강한 학생
    @Query("""
            select distinct e.student.id from ClassEnrollment e
            where e.academyClass.store.id = :storeId and e.startDate <= :to and (e.endDate is null or e.endDate >= :from)
            """)
    List<Long> findStudentIdsBetween(@Param("storeId") Long storeId, @Param("from") LocalDate from,
                                     @Param("to") LocalDate to);

    // 그날 이 반들을 수강 중인 학생 (오늘 출석 보드에 소속 반 이름도 쓰므로 함께)
    @Query("""
            select e from ClassEnrollment e join fetch e.student s left join fetch s.group
            where e.academyClass.id in :classIds and e.startDate <= :date and (e.endDate is null or e.endDate >= :date)
            order by e.student.name, e.student.id
            """)
    List<ClassEnrollment> findByClassesOn(@Param("classIds") Collection<Long> classIds, @Param("date") LocalDate date);

    // 학생 파기 배치: 한 학생의 수강 기록 전부 (끝난 것 포함)
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from ClassEnrollment x where x.student.id = :studentId")
    int deleteAllOfStudent(@Param("studentId") Long studentId);
}
