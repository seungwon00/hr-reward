package com.seungwon.hrreward.studentattendance.domain;

import com.seungwon.hrreward.student.domain.Student;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Predicate;

/** 마감 시점 학생 한 명의 한 달 출석 요약 (삽입만) */
@Getter
@Entity
@Table(name = "student_closing_summaries")
@EntityListeners(AuditingEntityListener.class)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentClosingSummary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "closing_id", nullable = false, updatable = false)
    private StudentAttendanceClosing closing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private Student student;

    @Column(name = "session_count", nullable = false, updatable = false)
    private int sessionCount;

    @Column(name = "attended_count", nullable = false, updatable = false)
    private int attendedCount;

    @Column(name = "late_count", nullable = false, updatable = false)
    private int lateCount;

    @Column(name = "early_leave_count", nullable = false, updatable = false)
    private int earlyLeaveCount;

    @Column(name = "absent_count", nullable = false, updatable = false)
    private int absentCount;

    @Column(name = "excused_count", nullable = false, updatable = false)
    private int excusedCount;

    @Column(name = "missing_check_out_count", nullable = false, updatable = false)
    private int missingCheckOutCount;

    @Column(name = "attendance_days", nullable = false, updatable = false)
    private int attendanceDays;

    @Column(name = "perfect", nullable = false, updatable = false)
    private boolean perfect;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public static StudentClosingSummary of(StudentAttendanceClosing closing, Student student,
                                           List<JudgedSession> sessions) {
        StudentClosingSummary summary = new StudentClosingSummary();
        summary.closing = closing;
        summary.student = student;
        summary.sessionCount = sessions.size();
        summary.attendedCount = count(sessions, s -> AttendanceCount.ATTENDED.contains(s.status()));
        summary.lateCount = count(sessions, SessionOutcome::late);
        summary.earlyLeaveCount = count(sessions, SessionOutcome::earlyLeave);
        summary.absentCount = count(sessions, s -> s.status() == SessionStatus.ABSENT);
        summary.excusedCount = count(sessions, s -> s.status() == SessionStatus.EXCUSED);
        summary.missingCheckOutCount = count(sessions, SessionOutcome::missingCheckOut);
        summary.attendanceDays = AttendanceCount.attendanceDays(sessions);
        summary.perfect = AttendanceCount.perfect(sessions);
        return summary;
    }

    private static int count(List<JudgedSession> sessions, Predicate<SessionOutcome> test) {
        return (int) sessions.stream().map(JudgedSession::outcome).filter(test).count();
    }
}
