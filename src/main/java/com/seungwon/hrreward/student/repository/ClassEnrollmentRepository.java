package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.ClassEnrollment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}
