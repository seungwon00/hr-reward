package com.seungwon.hrreward.student.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.AcademyClass;
import com.seungwon.hrreward.student.domain.ClassEnrollment;
import com.seungwon.hrreward.student.domain.IssuedPin;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.ConsentForm;
import com.seungwon.hrreward.student.domain.ConsentKind;
import com.seungwon.hrreward.student.domain.StudentConsent;
import com.seungwon.hrreward.student.domain.StudentGroup;
import com.seungwon.hrreward.student.domain.StudentStatus;
import com.seungwon.hrreward.student.dto.request.ConsentWithdrawRequest;
import com.seungwon.hrreward.student.dto.request.PaperConsentRequest;
import com.seungwon.hrreward.student.dto.request.StudentRegisterRequest;
import com.seungwon.hrreward.student.dto.request.StudentUpdateRequest;
import com.seungwon.hrreward.student.dto.response.ClassRef;
import com.seungwon.hrreward.student.dto.response.ConsentResponse;
import com.seungwon.hrreward.student.dto.response.StudentDetailResponse;
import com.seungwon.hrreward.student.dto.response.StudentPinResponse;
import com.seungwon.hrreward.student.dto.response.StudentResponse;
import com.seungwon.hrreward.student.repository.AcademyClassRepository;
import com.seungwon.hrreward.student.repository.ClassEnrollmentRepository;
import com.seungwon.hrreward.student.repository.StudentConsentRepository;
import com.seungwon.hrreward.student.repository.StudentRepository;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 학원 학생 관리 (MANAGER 이상). 등록은 보호자 서면 동의 기록과 함께 하고 바로 PIN을 발급한다 (설계 8.3).
 * PIN 원문은 등록·재발급 응답에서만 한 번 보여 준다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StudentService {

    private final StudentRepository studentRepository;
    private final StudentConsentRepository consentRepository;
    private final ClassEnrollmentRepository enrollmentRepository;
    private final AcademyClassRepository classRepository;
    private final AcademySettingsService settingsService;
    private final StudentPinIssuer pinIssuer;
    private final StudentPinHasher pinHasher;
    private final StudentGroupService groupService;
    private final StoreService storeService;
    private final UserService userService;
    private final Clock clock;

    @Transactional
    public StudentPinResponse register(Long storeId, Long userId, StudentRegisterRequest request) {
        Store store = storeService.requireAcademy(storeId);
        List<AcademyClass> classes = findActiveClasses(storeId, request.classIds());
        StudentGroup group = findGroup(storeId, request.groupId());
        LocalDateTime now = LocalDateTime.now(clock);

        IssuedPin pin = issuePin(storeId);
        Student student = Student.registerWithConsent(store, request.name(), request.grade(),
                userService.getReference(userId), pin, now);
        student.changeDetails(request.birthDate(), group, now.toLocalDate());
        savePinHolder(student);
        consentRepository.save(StudentConsent.paperGrant(student, request.consent().guardianName(),
                userService.getReference(userId), request.consent().evidenceNote(), now));
        LocalDate today = now.toLocalDate();
        enrollmentRepository.saveAll(classes.stream().map(c -> ClassEnrollment.start(c, student, today)).toList());

        return new StudentPinResponse(StudentResponse.of(student, classes.stream().map(ClassRef::from).toList(), today),
                pin.pin());
    }

    /**
     * @param status 비우면 수강 중(ACTIVE)만
     * @param classId 있으면 그 반을 수강 중인 학생만
     * @param groupId 있으면 그 소속 반 학생만
     */
    public List<StudentResponse> getStudents(Long storeId, StudentStatus status, Long classId, Long groupId, String q) {
        storeService.requireAcademy(storeId);
        List<Student> students = studentRepository.search(storeId, List.of(status == null ? StudentStatus.ACTIVE : status),
                q == null || q.isBlank() ? null : q.strip(), groupId);
        Map<Long, List<ClassRef>> classes = ongoingClasses(students);
        LocalDate today = LocalDate.now(clock);
        return students.stream()
                .map(s -> StudentResponse.of(s, classes.getOrDefault(s.getId(), List.of()), today))
                .filter(r -> classId == null || r.classes().stream().anyMatch(c -> c.classId().equals(classId)))
                .toList();
    }

    public StudentDetailResponse getStudent(Long storeId, Long studentId) {
        storeService.requireAcademy(storeId);
        return toDetail(getStudentOf(storeId, studentId));
    }

    @Transactional
    public StudentResponse update(Long storeId, Long studentId, StudentUpdateRequest request) {
        storeService.requireAcademy(storeId);
        Student student = getStudentOf(storeId, studentId);
        // 생년월일은 그것을 수집 항목에 넣은 동의서(v2 이상)로 동의를 받은 학생만 (비우기는 언제든)
        if (request.birthDate() != null && !birthDateConsented(student)) {
            throw new BusinessException(ErrorCode.STUDENT_BIRTH_DATE_CONSENT_REQUIRED);
        }
        student.rename(request.name(), request.grade());
        student.changeDetails(request.birthDate(), findGroup(storeId, request.groupId()), LocalDate.now(clock));
        return toResponse(student);
    }

    /**
     * 보호자 서면 동의를 다시 기록한다 (지금 문안 버전으로). 동의서 문안이 바뀌어 새 동의서를 받았을 때 —
     * 예: 생년월일 항목이 없는 v1 동의 학생에게 v2 동의서를 받으면 생년월일을 입력할 수 있다
     */
    @Transactional
    public StudentDetailResponse recordConsent(Long storeId, Long studentId, Long userId, PaperConsentRequest request) {
        storeService.requireAcademy(storeId);
        Student student = lockStudent(storeId, studentId);
        student.requireActive();
        consentRepository.save(StudentConsent.paperGrant(student, request.guardianName(),
                userService.getReference(userId), request.evidenceNote(), LocalDateTime.now(clock)));
        return toDetail(student);
    }

    // PIN을 잃어버렸거나 남이 알게 됐을 때. 예전 PIN은 바로 못 쓴다
    @Transactional
    public StudentPinResponse reissuePin(Long storeId, Long studentId) {
        storeService.requireAcademy(storeId);
        Student student = lockStudent(storeId, studentId);
        student.requireActive();
        IssuedPin pin = issuePin(storeId);
        student.reissuePin(pin, LocalDateTime.now(clock));
        savePinHolder(student);
        return new StudentPinResponse(toResponse(student), pin.pin());
    }

    // 퇴원: PIN 삭제, 수강 종료, 보관 기간 뒤 파기 예정
    @Transactional
    public StudentResponse leave(Long storeId, Long studentId) {
        storeService.requireAcademy(storeId);
        Student student = lockStudent(storeId, studentId);
        LocalDateTime now = LocalDateTime.now(clock);
        student.leave(now, settingsService.getOrDefault(storeId).getRetentionDaysAfterLeave());
        endEnrollments(student, now.toLocalDate());
        return StudentResponse.of(student, List.of(), now.toLocalDate());
    }

    // 보호자 동의 철회: 즉시 사용 중지(PIN 삭제, 수강 종료)하고 파기 대상으로 (설계 8.4)
    @Transactional
    public StudentDetailResponse withdrawConsent(Long storeId, Long studentId, Long userId,
                                                 ConsentWithdrawRequest request) {
        storeService.requireAcademy(storeId);
        Student student = lockStudent(storeId, studentId);
        LocalDateTime now = LocalDateTime.now(clock);
        student.withdrawConsent(now);
        consentRepository.save(StudentConsent.paperWithdraw(student, request.guardianName(),
                userService.getReference(userId), request.evidenceNote(), now));
        endEnrollments(student, now.toLocalDate());
        return toDetail(student);
    }

    /** 태블릿 PIN 조회: 그 학원의 수강 중(ACTIVE) 학생만. PIN은 HMAC으로만 비교한다 */
    public Optional<Student> findActiveByPin(Long storeId, String pin) {
        return studentRepository.findByStoreIdAndPinHmacAndStatus(storeId, pinHasher.hash(storeId, pin),
                StudentStatus.ACTIVE);
    }

    /** 수강 중인 학생 (이름 순) */
    public List<Student> getActiveStudentEntities(Long storeId) {
        return studentRepository.search(storeId, List.of(StudentStatus.ACTIVE), null, null);
    }

    /** 다른 도메인(학생 출석)에서 학생 확인. 다른 학원 학생이면 404 */
    public Student getStudentEntity(Long storeId, Long studentId) {
        return getStudentOf(storeId, studentId);
    }

    /** 등원·하원·출석 수정을 학생 단위로 직렬화하는 학생 행 락. 다른 학원 학생이면 404 */
    @Transactional
    public Student lockStudentEntity(Long storeId, Long studentId) {
        return lockStudent(storeId, studentId);
    }

    /** 여러 학생 행을 id 순으로 잠근다 (학생 월 마감) */
    @Transactional
    public List<Student> lockStudentEntities(Long storeId, Collection<Long> studentIds) {
        return studentIds.isEmpty() ? List.of() : studentRepository.findAllForUpdate(storeId, studentIds);
    }

    private IssuedPin issuePin(Long storeId) {
        int length = settingsService.getOrDefault(storeId).getPinLength();
        return pinIssuer.issue(storeId, length, hmac -> studentRepository.existsByStoreIdAndPinHmac(storeId, hmac));
    }

    // 같은 순간 다른 등록이 같은 PIN을 가져간 경우 DB 유니크가 막는다 → 다시 시도하도록 E004
    private void savePinHolder(Student student) {
        try {
            studentRepository.saveAndFlush(student);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.PIN_GENERATION_FAILED);
        }
    }

    private List<AcademyClass> findActiveClasses(Long storeId, List<Long> classIds) {
        if (classIds == null || classIds.isEmpty()) {
            return List.of();
        }
        List<Long> distinct = classIds.stream().distinct().toList();
        List<AcademyClass> classes = classRepository.findAllByIdInAndStoreId(distinct, storeId);
        if (classes.size() != distinct.size()) {
            throw new BusinessException(ErrorCode.CLASS_NOT_FOUND);
        }
        classes.forEach(AcademyClass::requireActive);
        return classes;
    }

    // 고른 소속 반 (선택). 다른 학원 반 404, 닫은 반 409
    private StudentGroup findGroup(Long storeId, Long groupId) {
        return groupId == null ? null : groupService.getOpenGroup(storeId, groupId);
    }

    private void endEnrollments(Student student, LocalDate lastDate) {
        enrollmentRepository.findOngoingByStudents(List.of(student.getId())).forEach(e -> e.end(lastDate));
    }

    private Map<Long, List<ClassRef>> ongoingClasses(List<Student> students) {
        if (students.isEmpty()) {
            return Map.of();
        }
        return enrollmentRepository.findOngoingByStudents(students.stream().map(Student::getId).toList()).stream()
                .collect(Collectors.groupingBy(e -> e.getStudent().getId(),
                        Collectors.mapping(e -> ClassRef.from(e.getAcademyClass()),
                                Collectors.toCollection(ArrayList::new))));
    }

    private StudentResponse toResponse(Student student) {
        return StudentResponse.of(student, ongoingClasses(List.of(student)).getOrDefault(student.getId(), List.of()),
                LocalDate.now(clock));
    }

    private StudentDetailResponse toDetail(Student student) {
        List<StudentConsent> consents = consentRepository.findByStudentIdOrderByOccurredAtAscIdAsc(student.getId());
        return new StudentDetailResponse(toResponse(student), consents.stream().map(ConsentResponse::from).toList(),
                coversBirthDate(consents));
    }

    private boolean birthDateConsented(Student student) {
        return coversBirthDate(consentRepository.findByStudentIdOrderByOccurredAtAscIdAsc(student.getId()));
    }

    // 가장 최근 동의(GRANT) 기록의 문안 버전이 생년월일을 포함하는가
    private static boolean coversBirthDate(List<StudentConsent> consents) {
        return consents.reversed().stream()
                .filter(c -> c.getKind() == ConsentKind.GRANT)
                .findFirst()
                .map(c -> ConsentForm.coversBirthDate(c.getConsentVersion()))
                .orElse(false);
    }

    // 다른 학원의 학생이면 존재를 드러내지 않도록 404
    private Student getStudentOf(Long storeId, Long studentId) {
        return studentRepository.findByIdAndStoreId(studentId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_NOT_FOUND));
    }

    private Student lockStudent(Long storeId, Long studentId) {
        return studentRepository.findByIdAndStoreIdForUpdate(studentId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_NOT_FOUND));
    }
}
