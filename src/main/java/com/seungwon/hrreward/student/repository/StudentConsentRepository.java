package com.seungwon.hrreward.student.repository;

import com.seungwon.hrreward.student.domain.StudentConsent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StudentConsentRepository extends JpaRepository<StudentConsent, Long> {

    List<StudentConsent> findByStudentIdOrderByOccurredAtAscIdAsc(Long studentId);
}
