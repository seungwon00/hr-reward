package com.seungwon.hrreward.student.service;

import com.seungwon.hrreward.student.domain.AcademyClass;
import com.seungwon.hrreward.student.domain.AcademyHoliday;
import com.seungwon.hrreward.student.domain.ClassEnrollment;
import com.seungwon.hrreward.student.domain.ClassSchedule;
import com.seungwon.hrreward.student.domain.PlannedSession;
import com.seungwon.hrreward.student.domain.SessionRoster;
import com.seungwon.hrreward.student.domain.SessionRoster.RosterStudent;
import com.seungwon.hrreward.student.repository.AcademyClassRepository;
import com.seungwon.hrreward.student.repository.AcademyHolidayRepository;
import com.seungwon.hrreward.student.repository.ClassEnrollmentRepository;
import com.seungwon.hrreward.student.repository.ClassScheduleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * 수업 회차 계산: 수강 기간 × 요일 시간표(유효 기간) − 휴원·휴강 (설계 academy.md 5.2).
 * 회차는 저장하지 않고 필요할 때 계산한다. 시간표를 바꿔도 지난 회차가 바뀌지 않는 건 시간표의 유효 기간 덕분이다.
 * 학원 여부·권한 확인은 부르는 쪽이 한다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class SessionPlanService {

    private final AcademyClassRepository classRepository;
    private final ClassScheduleRepository scheduleRepository;
    private final ClassEnrollmentRepository enrollmentRepository;
    private final AcademyHolidayRepository holidayRepository;

    /**
     * 그날 학원의 회차와 수강생 (오늘 출석 보드).
     *
     * @param teacherMemberId 있으면 그 강사가 담당하는 반만
     */
    public List<SessionRoster> rostersOn(Long storeId, LocalDate date, Long teacherMemberId) {
        List<AcademyClass> classes = teacherMemberId == null
                ? classRepository.findByStore(storeId, true)
                : classRepository.findActiveByTeacher(storeId, teacherMemberId);
        if (classes.isEmpty()) {
            return List.of();
        }
        Map<Long, AcademyClass> classById = classes.stream()
                .collect(Collectors.toMap(AcademyClass::getId, c -> c));
        Holidays holidays = holidays(storeId, date, date);
        Map<Long, List<RosterStudent>> students = enrollmentRepository.findByClassesOn(classById.keySet(), date).stream()
                .collect(Collectors.groupingBy(e -> e.getAcademyClass().getId(), Collectors.mapping(
                        e -> RosterStudent.of(e.getStudent()),
                        Collectors.collectingAndThen(Collectors.toList(), l -> l.stream().distinct().toList()))));

        List<SessionRoster> rosters = new ArrayList<>();
        for (ClassSchedule schedule : scheduleRepository.findOverlapping(classById.keySet(), date, date)) {
            AcademyClass academyClass = classById.get(schedule.getAcademyClass().getId());
            if (!holdsOn(schedule, date, holidays)) {
                continue;
            }
            var teacher = academyClass.getTeacher();
            rosters.add(new SessionRoster(session(schedule, academyClass, date),
                    teacher == null ? null : teacher.getId(), teacher == null ? null : teacher.getUser().getName(),
                    students.getOrDefault(academyClass.getId(), List.of())));
        }
        rosters.sort(Comparator.comparing((SessionRoster r) -> r.session().startTime())
                .thenComparing(r -> r.session().className()));
        return rosters;
    }

    /**
     * 한 학생의 [from, to] 회차 (수강한 날만). 날짜·시작 시각 순
     *
     * @param teacherMemberId 있으면 그 강사가 담당하는 반의 회차만
     */
    public List<PlannedSession> sessionsOf(Long storeId, Long studentId, LocalDate from, LocalDate to,
                                           Long teacherMemberId) {
        List<ClassEnrollment> enrollments = enrollmentRepository.findByStudentBetween(studentId, from, to).stream()
                .filter(e -> teacherMemberId == null || e.getAcademyClass().isTaughtBy(teacherMemberId))
                .toList();
        if (enrollments.isEmpty()) {
            return List.of();
        }
        Map<Long, List<ClassSchedule>> schedules = scheduleRepository.findOverlapping(
                        enrollments.stream().map(e -> e.getAcademyClass().getId()).distinct().toList(), from, to)
                .stream().collect(Collectors.groupingBy(s -> s.getAcademyClass().getId()));
        Holidays holidays = holidays(storeId, from, to);

        List<PlannedSession> sessions = new ArrayList<>();
        for (ClassEnrollment enrollment : enrollments) {
            AcademyClass academyClass = enrollment.getAcademyClass();
            LocalDate first = max(from, enrollment.getStartDate());
            LocalDate last = enrollment.getEndDate() == null ? to : min(to, enrollment.getEndDate());
            for (LocalDate date = first; !date.isAfter(last); date = date.plusDays(1)) {
                for (ClassSchedule schedule : schedules.getOrDefault(academyClass.getId(), List.of())) {
                    if (holdsOn(schedule, date, holidays)) {
                        sessions.add(session(schedule, academyClass, date));
                    }
                }
            }
        }
        // 같은 날 수강을 끝냈다 다시 넣은 경우 같은 회차가 두 번 나오지 않게
        return sessions.stream().distinct()
                .sorted(Comparator.comparing(PlannedSession::date).thenComparing(PlannedSession::startTime)
                        .thenComparing(PlannedSession::className))
                .toList();
    }

    /** [from, to] 중 하루라도 수강한 학생 (월 마감 대상 후보) */
    public List<Long> studentIdsEnrolledBetween(Long storeId, LocalDate from, LocalDate to) {
        return enrollmentRepository.findStudentIdsBetween(storeId, from, to);
    }

    /** 그 학생의 그 회차가 실제로 있는지 (사유 결석·출석 인정 표시 전 확인) */
    public Optional<PlannedSession> findSession(Long storeId, Long studentId, Long scheduleId, LocalDate date) {
        return sessionsOf(storeId, studentId, date, date, null).stream()
                .filter(s -> s.scheduleId().equals(scheduleId))
                .findFirst();
    }

    /** 사유 결석·출석 인정 기록에 걸 시간표 행 (findSession으로 확인한 id에만) */
    public ClassSchedule scheduleReference(Long scheduleId) {
        return scheduleRepository.getReferenceById(scheduleId);
    }

    /**
     * 연간 달력용 수업 (운영을 멈춘 수업 포함: 멈춘 날 이후 시간표는 이미 끝나 있다).
     *
     * @param teacherMemberId 있으면 그 강사가 지금 담당하는 수업만
     */
    public List<AcademyClass> classesOf(Long storeId, Long teacherMemberId) {
        return classRepository.findByStore(storeId, true).stream()
                .filter(c -> teacherMemberId == null || c.isTaughtBy(teacherMemberId))
                .toList();
    }

    /** [from, to] 날짜별 회차 수 (시간표 유효 기간·요일, 휴원·휴강 반영). 회차가 없는 날은 빠진다. 날짜 순 */
    public SortedMap<LocalDate, Integer> sessionCounts(Long storeId, Collection<Long> classIds, LocalDate from,
                                                       LocalDate to) {
        SortedMap<LocalDate, Integer> counts = new TreeMap<>();
        if (classIds.isEmpty()) {
            return counts;
        }
        List<ClassSchedule> schedules = scheduleRepository.findOverlapping(classIds, from, to);
        Holidays holidays = holidays(storeId, from, to);
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            for (ClassSchedule schedule : schedules) {
                if (holdsOn(schedule, date, holidays)) {
                    counts.merge(date, 1, Integer::sum);
                }
            }
        }
        return counts;
    }

    public List<AcademyHoliday> holidaysBetween(Long storeId, LocalDate from, LocalDate to) {
        return holidayRepository.findBetween(storeId, from, to);
    }

    private Holidays holidays(Long storeId, LocalDate from, LocalDate to) {
        return new Holidays(holidayRepository.findBetween(storeId, from, to));
    }

    private static boolean holdsOn(ClassSchedule schedule, LocalDate date, Holidays holidays) {
        return schedule.isValidOn(date)
                && schedule.day() == date.getDayOfWeek()
                && !holidays.closes(date, schedule.getAcademyClass().getId());
    }

    private static PlannedSession session(ClassSchedule schedule, AcademyClass academyClass, LocalDate date) {
        return new PlannedSession(schedule.getId(), academyClass.getId(), academyClass.getName(), date,
                schedule.getStartTime(), schedule.getEndTime());
    }

    private static LocalDate max(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    // 학원 전체 휴원(반 없음) 또는 그 반 휴강이면 그날 그 반 회차가 없다
    // 날짜별로 묶어 두어 1년 치를 셀 때도 날마다 목록 전체를 훑지 않는다
    private record Holidays(Map<LocalDate, List<AcademyHoliday>> byDate) {
        Holidays(List<AcademyHoliday> holidays) {
            this(holidays.stream().collect(Collectors.groupingBy(AcademyHoliday::getHolidayDate)));
        }

        boolean closes(LocalDate date, Long classId) {
            return byDate.getOrDefault(date, List.of()).stream()
                    .anyMatch(h -> h.getAcademyClass() == null || h.getAcademyClass().getId().equals(classId));
        }
    }
}
