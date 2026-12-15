package com.seungwon.hrreward.student.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.AcademyClass;
import com.seungwon.hrreward.student.domain.ClassEnrollment;
import com.seungwon.hrreward.student.domain.ClassSchedule;
import com.seungwon.hrreward.student.domain.ClassSlot;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.dto.request.ClassRequest;
import com.seungwon.hrreward.student.dto.request.ClassScheduleRequest;
import com.seungwon.hrreward.student.dto.request.EnrollmentRequest;
import com.seungwon.hrreward.student.dto.response.ClassResponse;
import com.seungwon.hrreward.student.dto.response.ClassScheduleResponse;
import com.seungwon.hrreward.student.dto.response.ClassStudentResponse;
import com.seungwon.hrreward.student.repository.AcademyClassRepository;
import com.seungwon.hrreward.student.repository.ClassEnrollmentRepository;
import com.seungwon.hrreward.student.repository.ClassScheduleRepository;
import com.seungwon.hrreward.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 반·요일 시간표·수강 관리 (MANAGER 이상). 강사는 담당 반 조회만 (getMyClasses).
 * 시간표는 유효 기간으로 바꾼다: 적용 시작일 전날까지는 예전 시간표, 그날부터 새 시간표 (지난 판정이 바뀌지 않는다)
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ClassroomService {

    private final AcademyClassRepository classRepository;
    private final ClassScheduleRepository scheduleRepository;
    private final ClassEnrollmentRepository enrollmentRepository;
    private final StudentRepository studentRepository;
    private final StoreService storeService;
    private final StoreMemberService storeMemberService;
    private final Clock clock;

    public List<ClassResponse> getClasses(Long storeId, boolean includeInactive) {
        storeService.requireAcademy(storeId);
        return toResponses(classRepository.findByStore(storeId, includeInactive));
    }

    public ClassResponse getClass(Long storeId, Long classId) {
        storeService.requireAcademy(storeId);
        return toResponse(getClassOf(storeId, classId));
    }

    // 강사: 내가 담당하는 운영 중인 반과 그 반 학생 (설계 4.5)
    public List<ClassResponse> getMyClasses(Long storeId, Long userId) {
        storeService.requireAcademy(storeId);
        Long memberId = storeMemberService.getActor(storeId, userId).memberId();
        return toResponses(classRepository.findActiveByTeacher(storeId, memberId));
    }

    @Transactional
    public ClassResponse create(Long storeId, ClassRequest request) {
        Store store = storeService.requireAcademy(storeId);
        requireUniqueName(storeId, request.name().strip());
        AcademyClass academyClass = AcademyClass.create(store, request.name(),
                resolveTeacher(storeId, request.teacherMemberId()));
        saveNamed(academyClass);
        return toResponse(academyClass);
    }

    @Transactional
    public ClassResponse update(Long storeId, Long classId, ClassRequest request) {
        storeService.requireAcademy(storeId);
        AcademyClass academyClass = getClassOf(storeId, classId);
        String name = request.name().strip();
        if (academyClass.isActive() && !academyClass.getName().equals(name)) {
            requireUniqueName(storeId, name);
        }
        academyClass.change(name, resolveTeacher(storeId, request.teacherMemberId()));
        saveNamed(academyClass);
        return toResponse(academyClass);
    }

    // 운영 중지: 내일부터 시간표가 없고, 수강은 오늘까지로 끝낸다
    @Transactional
    public ClassResponse deactivate(Long storeId, Long classId) {
        storeService.requireAcademy(storeId);
        AcademyClass academyClass = lockClass(storeId, classId);
        LocalDate today = LocalDate.now(clock);
        academyClass.deactivate();
        endSchedulesFrom(academyClass, today.plusDays(1));
        enrollmentRepository.findOngoingByClasses(List.of(classId)).forEach(e -> e.end(today));
        return toResponse(academyClass);
    }

    @Transactional
    public ClassResponse activate(Long storeId, Long classId) {
        storeService.requireAcademy(storeId);
        AcademyClass academyClass = lockClass(storeId, classId);
        if (!academyClass.isActive()) {
            requireUniqueName(storeId, academyClass.getName());
            academyClass.activate();
            saveNamed(academyClass);
        }
        return toResponse(academyClass);
    }

    /**
     * 시간표 교체. effectiveFrom 전날까지 유효하던 행은 그날까지로 끝내고, effectiveFrom 이후에 시작하던(예정) 행은 지운다.
     * 지난 날짜는 바꿀 수 없다 (effectiveFrom ≥ 오늘). 같은 요일 안에서 시간이 겹치면 E006
     */
    @Transactional
    public ClassResponse replaceSchedules(Long storeId, Long classId, ClassScheduleRequest request) {
        storeService.requireAcademy(storeId);
        AcademyClass academyClass = lockClass(storeId, classId);
        academyClass.requireActive();
        LocalDate from = request.effectiveFrom();
        if (from.isBefore(LocalDate.now(clock))) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "적용 시작일은 오늘이나 그 뒤여야 합니다.");
        }
        List<ClassSlot> slots = request.slots().stream()
                .map(s -> new ClassSlot(DayOfWeek.of(s.dayOfWeek()), s.startTime(), s.endTime()))
                .toList();
        ClassSlot.requireNoOverlap(slots);

        endSchedulesFrom(academyClass, from);
        scheduleRepository.saveAll(slots.stream().map(s -> ClassSchedule.create(academyClass, s, from)).toList());
        scheduleRepository.flush();
        return toResponse(academyClass);
    }

    @Transactional
    public ClassResponse enroll(Long storeId, Long classId, EnrollmentRequest request) {
        storeService.requireAcademy(storeId);
        AcademyClass academyClass = lockClass(storeId, classId);
        academyClass.requireActive();
        Student student = studentRepository.findByIdAndStoreId(request.studentId(), storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_NOT_FOUND));
        student.requireActive();
        if (enrollmentRepository.findOngoing(classId, student.getId()).isPresent()) {
            throw new BusinessException(ErrorCode.ENROLLMENT_DUPLICATE);
        }
        try {
            enrollmentRepository.saveAndFlush(ClassEnrollment.start(academyClass, student, LocalDate.now(clock)));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.ENROLLMENT_DUPLICATE);
        }
        return toResponse(academyClass);
    }

    // 수강 종료: 오늘까지 수강한 것으로 남긴다
    @Transactional
    public ClassResponse unenroll(Long storeId, Long classId, Long studentId) {
        storeService.requireAcademy(storeId);
        AcademyClass academyClass = lockClass(storeId, classId);
        ClassEnrollment enrollment = enrollmentRepository.findOngoing(classId, studentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ENROLLMENT_NOT_FOUND));
        enrollment.end(LocalDate.now(clock));
        return toResponse(academyClass);
    }

    // 다른 학원의 반이면 존재를 드러내지 않도록 404
    AcademyClass getClassOf(Long storeId, Long classId) {
        return classRepository.findByIdAndStoreId(classId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CLASS_NOT_FOUND));
    }

    private AcademyClass lockClass(Long storeId, Long classId) {
        return classRepository.findByIdAndStoreIdForUpdate(classId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CLASS_NOT_FOUND));
    }

    private void endSchedulesFrom(AcademyClass academyClass, LocalDate from) {
        for (ClassSchedule schedule : scheduleRepository.findValidFrom(List.of(academyClass.getId()), from)) {
            if (schedule.startsOnOrAfter(from)) {
                scheduleRepository.delete(schedule);
            } else {
                schedule.endBefore(from);
            }
        }
    }

    // 담당 강사는 이 학원의 근무 중 구성원 (역할 무관). 다른 학원의 memberId면 404
    private StoreMember resolveTeacher(Long storeId, Long memberId) {
        if (memberId == null) {
            return null;
        }
        StoreMember member = storeMemberService.getMember(storeId, memberId);
        if (member.getStatus() != StoreMemberStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.INVALID_MEMBER_STATUS);
        }
        return member;
    }

    private void requireUniqueName(Long storeId, String name) {
        if (classRepository.existsByStoreIdAndNameAndActiveTrue(storeId, name)) {
            throw new BusinessException(ErrorCode.CLASS_NAME_DUPLICATE);
        }
    }

    // 동시에 같은 이름을 만든 경우 DB 유니크(store_id, active_name)가 막는다
    private void saveNamed(AcademyClass academyClass) {
        try {
            classRepository.saveAndFlush(academyClass);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.CLASS_NAME_DUPLICATE);
        }
    }

    private ClassResponse toResponse(AcademyClass academyClass) {
        return toResponses(List.of(academyClass)).getFirst();
    }

    private List<ClassResponse> toResponses(List<AcademyClass> classes) {
        if (classes.isEmpty()) {
            return List.of();
        }
        List<Long> ids = classes.stream().map(AcademyClass::getId).toList();
        Map<Long, List<ClassScheduleResponse>> schedules = scheduleRepository.findValidFrom(ids, LocalDate.now(clock))
                .stream()
                .collect(Collectors.groupingBy(s -> s.getAcademyClass().getId(),
                        Collectors.mapping(ClassScheduleResponse::from, Collectors.toList())));
        Map<Long, List<ClassStudentResponse>> students = enrollmentRepository.findOngoingByClasses(ids).stream()
                .collect(Collectors.groupingBy(e -> e.getAcademyClass().getId(),
                        Collectors.mapping(ClassStudentResponse::from, Collectors.toList())));
        return classes.stream()
                .map(c -> ClassResponse.of(c, schedules.getOrDefault(c.getId(), List.of()),
                        students.getOrDefault(c.getId(), List.of())))
                .toList();
    }
}
