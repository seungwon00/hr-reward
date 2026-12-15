package com.seungwon.hrreward.studentattendance.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.student.domain.ClassSchedule;
import com.seungwon.hrreward.student.domain.Student;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
 * 원장 처리: 학생의 수업 회차(시간표 행 × 날짜) 하나를 사유 결석 또는 출석 인정으로 표시한다. 회차당 1개, 바꾸면 덮어쓴다
 */
@Getter
@Entity
@Table(name = "student_session_marks")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentSessionMark extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "class_schedule_id", nullable = false, updatable = false)
    private ClassSchedule classSchedule;

    @Column(name = "session_date", nullable = false, updatable = false)
    private LocalDate sessionDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20)
    private SessionMarkType type;

    @Column(name = "memo", length = 100)
    private String memo;

    @Column(name = "marked_by", nullable = false)
    private Long markedBy;

    private StudentSessionMark(Student student, ClassSchedule classSchedule, LocalDate sessionDate) {
        this.student = student;
        this.classSchedule = classSchedule;
        this.sessionDate = sessionDate;
    }

    public static StudentSessionMark of(Student student, ClassSchedule classSchedule, LocalDate sessionDate,
                                        SessionMarkType type, String memo, Long userId, LocalDate today) {
        StudentSessionMark mark = new StudentSessionMark(student, classSchedule, sessionDate);
        mark.change(type, memo, userId, today);
        return mark;
    }

    /** 사유 결석은 미리 표시할 수 있고(병원 예약 등), 출석 인정은 이미 있었던 수업에만 한다 */
    public void change(SessionMarkType type, String memo, Long userId, LocalDate today) {
        if (type == SessionMarkType.PRESENT_OVERRIDE && sessionDate.isAfter(today)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "출석 인정은 오늘이나 지난 수업에만 할 수 있습니다.");
        }
        this.type = type;
        this.memo = memo == null || memo.isBlank() ? null : memo.strip();
        this.markedBy = userId;
    }
}
