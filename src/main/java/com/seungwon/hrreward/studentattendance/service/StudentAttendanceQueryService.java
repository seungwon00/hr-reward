package com.seungwon.hrreward.studentattendance.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.AcademySettings;
import com.seungwon.hrreward.student.domain.PlannedSession;
import com.seungwon.hrreward.student.domain.SessionRoster;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.service.AcademySettingsService;
import com.seungwon.hrreward.student.service.SessionPlanService;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentattendance.domain.DayPresence;
import com.seungwon.hrreward.studentattendance.domain.JudgedSession;
import com.seungwon.hrreward.studentattendance.domain.SessionOutcome;
import com.seungwon.hrreward.studentattendance.domain.StudentSessionMark;
import com.seungwon.hrreward.studentattendance.domain.StudentSessionPolicy;
import com.seungwon.hrreward.studentattendance.domain.StudentVisit;
import com.seungwon.hrreward.studentattendance.domain.VisitSpan;
import com.seungwon.hrreward.studentattendance.dto.response.SessionAttendance;
import com.seungwon.hrreward.studentattendance.dto.response.StudentAttendanceResponse;
import com.seungwon.hrreward.studentattendance.dto.response.StudentAttendanceResponse.CalendarSession;
import com.seungwon.hrreward.studentattendance.dto.response.StudentAttendanceResponse.HolidayRef;
import com.seungwon.hrreward.studentattendance.dto.response.StudentVisitResponse;
import com.seungwon.hrreward.studentattendance.dto.response.TodayBoardResponse;
import com.seungwon.hrreward.studentattendance.dto.response.TodayBoardResponse.BoardSession;
import com.seungwon.hrreward.studentattendance.dto.response.TodayBoardResponse.BoardStudent;
import com.seungwon.hrreward.studentattendance.repository.StudentSessionMarkRepository;
import com.seungwon.hrreward.studentattendance.repository.StudentVisitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 학생 출석 조회: 오늘 출석 보드와 학생별 달력 (설계 academy.md 6.1). 판정은 StudentSessionPolicy로 조회할 때 계산한다.
 * 강사(EMPLOYEE)는 담당 반만 본다 (설계 4.5)
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StudentAttendanceQueryService {

    private final StudentVisitRepository visitRepository;
    private final StudentSessionMarkRepository markRepository;
    private final SessionPlanService sessionPlanService;
    private final StudentService studentService;
    private final AcademySettingsService settingsService;
    private final StoreService storeService;
    private final StoreMemberService storeMemberService;
    private final Clock clock;

    /** @param date 비우면 오늘 */
    public TodayBoardResponse getBoard(Long storeId, Long userId, LocalDate date) {
        storeService.requireAcademy(storeId);
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate day = date == null ? now.toLocalDate() : date;
        List<SessionRoster> rosters = sessionPlanService.rostersOn(storeId, day, teacherFilter(storeId, userId));

        Set<Long> studentIds = rosters.stream().flatMap(r -> r.students().stream())
                .map(SessionRoster.RosterStudent::studentId).collect(Collectors.toSet());
        Records records = records(studentIds, day, day);
        AcademySettings settings = settingsService.getOrDefault(storeId);

        List<BoardSession> sessions = rosters.stream()
                .map(r -> new BoardSession(r.session().scheduleId(), r.session().classId(), r.session().className(),
                        r.teacherName(), r.session().startTime(), r.session().endTime(),
                        r.students().stream()
                                .map(s -> new BoardStudent(s.studentId(), s.name(), s.grade(), s.groupId(), s.groupName(),
                                        DayPresence.of(spans(records, s.studentId()), now),
                                        attendance(r.session(), s.studentId(), records, settings, now)))
                                .toList()))
                .toList();
        return new TodayBoardResponse(day, sessions);
    }

    /**
     * 학생 한 명의 한 달. 강사는 담당 반 회차만 보고 방문 원본은 받지 않는다.
     * 강사가 그달 담당 반에서 가르치지 않은 학생이면 존재를 드러내지 않도록 404
     */
    public StudentAttendanceResponse getMonth(Long storeId, Long userId, Long studentId, YearMonth month) {
        storeService.requireAcademy(storeId);
        return month(storeId, teacherFilter(storeId, userId), studentId, month);
    }

    /** 보호자가 보는 자녀의 한 달 (전체 회차·방문). 보호자 확인은 부르는 쪽(보호자 도메인)이 한다 */
    public StudentAttendanceResponse getMonthForGuardian(Long storeId, Long studentId, YearMonth month) {
        return month(storeId, null, studentId, month);
    }

    /** 그날 등원한 방문 (무효 제외, 이른 것부터) */
    public List<StudentVisit> visitsOn(Long studentId, LocalDate date) {
        return visitRepository.findByStudentsBetween(List.of(studentId), date.atStartOfDay(),
                date.plusDays(1).atStartOfDay()).stream().filter(v -> !v.isVoided()).toList();
    }

    /** 보호자 피드: 자녀들의 등원 (최근 것부터, (시각, 방문 id)가 (before, beforeId)보다 앞) */
    public List<StudentVisit> findCheckInsBefore(Collection<Long> studentIds, LocalDateTime before, Long beforeId,
                                                 int limit) {
        return studentIds.isEmpty() ? List.of()
                : visitRepository.findCheckInsBefore(studentIds, before, beforeId, PageRequest.of(0, limit));
    }

    /** 보호자 피드: 자녀들의 하원 (최근 것부터, (시각, 방문 id)가 (before, beforeId)보다 앞) */
    public List<StudentVisit> findCheckOutsBefore(Collection<Long> studentIds, LocalDateTime before, Long beforeId,
                                                  int limit) {
        return studentIds.isEmpty() ? List.of()
                : visitRepository.findCheckOutsBefore(studentIds, before, beforeId, PageRequest.of(0, limit));
    }

    /** 이 시각 뒤의 등원·하원 수 (보호자 피드 안 읽음) */
    public long countVisitEventsAfter(Long studentId, LocalDateTime after) {
        return visitRepository.countCheckInsAfter(studentId, after) + visitRepository.countCheckOutsAfter(studentId, after);
    }

    private StudentAttendanceResponse month(Long storeId, Long teacher, Long studentId, YearMonth month) {
        Student student = studentService.getStudentEntity(storeId, studentId);
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();

        List<PlannedSession> sessions = sessionPlanService.sessionsOf(storeId, studentId, from, to, teacher);
        if (teacher != null && sessions.isEmpty()) {
            throw new BusinessException(ErrorCode.STUDENT_NOT_FOUND);
        }
        Records records = records(List.of(studentId), from, to);
        AcademySettings settings = settingsService.getOrDefault(storeId);

        List<CalendarSession> calendar = sessions.stream()
                .map(s -> new CalendarSession(s.date(), s.scheduleId(), s.classId(), s.className(), s.startTime(),
                        s.endTime(), attendance(s, studentId, records, settings, now)))
                .toList();
        List<StudentVisitResponse> visits = teacher != null ? null
                : records.visits().getOrDefault(studentId, List.of()).stream()
                .map(v -> StudentVisitResponse.of(v, now)).toList();
        Set<Long> classIds = sessions.stream().map(PlannedSession::classId).collect(Collectors.toSet());
        List<HolidayRef> holidays = sessionPlanService.holidaysBetween(storeId, from, to).stream()
                .filter(h -> h.getAcademyClass() == null || classIds.contains(h.getAcademyClass().getId()))
                .map(h -> new HolidayRef(h.getHolidayDate(),
                        h.getAcademyClass() == null ? null : h.getAcademyClass().getId(),
                        h.getAcademyClass() == null ? null : h.getAcademyClass().getName(), h.getReason()))
                .toList();
        return new StudentAttendanceResponse(student.getId(), student.getName(), month, calendar, visits, holidays);
    }

    /**
     * 한 학생의 [from, to] 회차와 판정 (포인트 출석 횟수·월 마감). 학원 여부·권한 확인은 부르는 쪽이 한다
     */
    public List<JudgedSession> judge(Long storeId, Long studentId, LocalDate from, LocalDate to) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<PlannedSession> sessions = sessionPlanService.sessionsOf(storeId, studentId, from, to, null);
        if (sessions.isEmpty()) {
            return List.of();
        }
        Records records = records(List.of(studentId), from, to);
        AcademySettings settings = settingsService.getOrDefault(storeId);
        return sessions.stream()
                .map(s -> new JudgedSession(s, outcome(s, studentId, records, settings, now)))
                .toList();
    }

    /** 지금 학원 안에 있나: 오늘 등원해서 아직 하원하지 않은 방문이 있다 (하원 누락으로 본 방문 제외) */
    public boolean isInAcademyNow(Long studentId) {
        LocalDateTime now = LocalDateTime.now(clock);
        return visitRepository.findOpen(studentId)
                .filter(v -> !StudentSessionPolicy.isMissedCheckOut(v.toSpan(), now))
                .isPresent();
    }

    // 강사면 그 강사의 직원 id (담당 반만), 실장 이상이면 null (전체)
    private Long teacherFilter(Long storeId, Long userId) {
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        return actor.role().isAtLeast(StoreRole.MANAGER) ? null : actor.memberId();
    }

    private Records records(Collection<Long> studentIds, LocalDate from, LocalDate to) {
        if (studentIds.isEmpty()) {
            return new Records(Map.of(), Map.of());
        }
        Map<Long, List<StudentVisit>> visits = visitRepository
                .findByStudentsBetween(studentIds, from.atStartOfDay(), to.plusDays(1).atStartOfDay()).stream()
                .collect(Collectors.groupingBy(v -> v.getStudent().getId()));
        Map<MarkKey, StudentSessionMark> marks = markRepository.findByStudentsBetween(studentIds, from, to).stream()
                .collect(Collectors.toMap(
                        m -> new MarkKey(m.getStudent().getId(), m.getClassSchedule().getId(), m.getSessionDate()),
                        m -> m));
        return new Records(visits, marks);
    }

    private static SessionAttendance attendance(PlannedSession session, Long studentId, Records records,
                                                AcademySettings settings, LocalDateTime now) {
        StudentSessionMark mark = records.marks().get(new MarkKey(studentId, session.scheduleId(), session.date()));
        return SessionAttendance.of(outcome(session, studentId, records, settings, now), mark);
    }

    private static SessionOutcome outcome(PlannedSession session, Long studentId, Records records,
                                          AcademySettings settings, LocalDateTime now) {
        StudentSessionMark mark = records.marks().get(new MarkKey(studentId, session.scheduleId(), session.date()));
        return StudentSessionPolicy.evaluate(session.startAt(), session.endAt(), spans(records, studentId),
                mark == null ? null : mark.getType(), settings.getStudentLateGraceMinutes(),
                settings.getStudentEarlyLeaveGraceMinutes(), now);
    }

    // 판정·지금 상태에 쓰는 방문 (무효 제외)
    private static List<VisitSpan> spans(Records records, Long studentId) {
        return records.visits().getOrDefault(studentId, List.of()).stream()
                .filter(v -> !v.isVoided())
                .map(StudentVisit::toSpan)
                .toList();
    }

    private record Records(Map<Long, List<StudentVisit>> visits, Map<MarkKey, StudentSessionMark> marks) {
    }

    private record MarkKey(Long studentId, Long scheduleId, LocalDate date) {
    }
}
