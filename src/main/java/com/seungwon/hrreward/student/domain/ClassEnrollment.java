package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 학생의 반 수강. [startDate, endDate] 동안 수강 (endDate 포함, null이면 진행 중)
 */
@Getter
@Entity
@Table(name = "class_enrollments")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ClassEnrollment extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_id", nullable = false, updatable = false)
    private AcademyClass academyClass;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Column(name = "start_date", nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    // 진행 중 수강 1개 제약용 생성 컬럼 (DB가 계산)
    @Column(name = "active_student_id", insertable = false, updatable = false)
    private Long activeStudentId;

    private ClassEnrollment(AcademyClass academyClass, Student student, LocalDate startDate) {
        this.academyClass = academyClass;
        this.student = student;
        this.startDate = startDate;
    }

    public static ClassEnrollment start(AcademyClass academyClass, Student student, LocalDate startDate) {
        return new ClassEnrollment(academyClass, student, startDate);
    }

    // 그날까지 수강한 것으로 끝낸다
    public void end(LocalDate lastDate) {
        this.endDate = lastDate.isBefore(startDate) ? startDate : lastDate;
    }

    public boolean isOngoing() {
        return endDate == null;
    }
}
