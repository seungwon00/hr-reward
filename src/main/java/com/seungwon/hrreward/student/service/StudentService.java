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
import com.seungwon.hrreward.student.domain.ConsentMethod;
import com.seungwon.hrreward.student.domain.ConsentWithdrawalRecord;
import com.seungwon.hrreward.student.domain.StudentConsent;
import com.seungwon.hrreward.student.domain.StudentDeactivatedEvent;
import com.seungwon.hrreward.student.domain.StudentGroup;
import com.seungwon.hrreward.student.domain.StudentStatus;
import com.seungwon.hrreward.student.dto.request.ConsentWithdrawRequest;
import com.seungwon.hrreward.student.dto.request.PaperConsentRequest;
import com.seungwon.hrreward.student.dto.request.StudentRegisterRequest;
import com.seungwon.hrreward.student.dto.request.StudentUpdateRequest;
import com.seungwon.hrreward.student.dto.response.ClassRef;
import com.seungwon.hrreward.student.dto.response.ConsentResponse;
import com.seungwon.hrreward.student.dto.response.PurgePendingResponse;
import com.seungwon.hrreward.student.dto.response.StudentDetailResponse;
import com.seungwon.hrreward.student.dto.response.StudentPinResponse;
import com.seungwon.hrreward.student.dto.response.StudentResponse;
import com.seungwon.hrreward.student.repository.AcademyClassRepository;
import com.seungwon.hrreward.student.repository.ClassEnrollmentRepository;
import com.seungwon.hrreward.student.repository.ConsentWithdrawalRecordRepository;
import com.seungwon.hrreward.student.repository.PurgeTarget;
import com.seungwon.hrreward.student.repository.StudentConsentRepository;
import com.seungwon.hrreward.student.repository.StudentRepository;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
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

    /** 학부모 앱 철회 뒤 파기까지 기다리는 날 (그 사이 원장이 서면 동의를 다시 기록하면 되살린다) */
    public static final int APP_WITHDRAWAL_GRACE_DAYS = 3;

    private final StudentRepository studentRepository;
    private final StudentConsentRepository consentRepository;
    private final ClassEnrollmentRepository enrollmentRepository;
    private final ConsentWithdrawalRecordRepository withdrawalRecordRepository;
    private final AcademyClassRepository classRepository;
    private final AcademySettingsService settingsService;
    private final StudentPinIssuer pinIssuer;
    private final StudentPinHasher pinHasher;
    private final StudentGroupService groupService;
    private final StoreService storeService;
    private final UserService userService;
    private final ApplicationEventPublisher events;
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
     * 보관 기간이 끝난 학생(파기 대기)은 빠진다 — 수는 {@link #countPurgePending}
     */
    public List<StudentResponse> getStudents(Long storeId, StudentStatus status, Long classId, Long groupId, String q) {
        storeService.requireAcademy(storeId);
        List<Student> students = studentRepository.search(storeId, List.of(status == null ? StudentStatus.ACTIVE : status),
                q == null || q.isBlank() ? null : q.strip(), groupId);
        LocalDate today = LocalDate.now(clock);
        students = students.stream().filter(s -> s.isRetainedOn(today)).toList();
        Map<Long, List<ClassRef>> classes = ongoingClasses(students);
        return students.stream()
                .map(s -> StudentResponse.of(s, classes.getOrDefault(s.getId(), List.of()), today))
                .filter(r -> classId == null || r.classes().stream().anyMatch(c -> c.classId().equals(classId)))
                .toList();
    }

    /** 원장 화면 "파기 대기": 보관 기간이 끝났지만 파기 배치가 아직 지우지 않은 학생 수 (이름은 주지 않는다) */
    public PurgePendingResponse countPurgePending(Long storeId) {
        storeService.requireAcademy(storeId);
        return new PurgePendingResponse(
                studentRepository.countByStoreIdAndPurgeAfterBefore(storeId, LocalDate.now(clock)));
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
     * 예: 생년월일 항목이 없는 v1 동의 학생에게 v2 동의서를 받으면 생년월일을 입력할 수 있다.
     * 철회한 학생이 아직 파기 전(파기 예정일까지)이면 되살린다: 파기 예정을 비우고 수강 중으로, 새 PIN은 응답에 1회만 (수강은 다시)
     */
    @Transactional
    public StudentDetailResponse recordConsent(Long storeId, Long studentId, Long userId, PaperConsentRequest request) {
        storeService.requireAcademy(storeId);
        Student student = lockStudent(storeId, studentId);
        LocalDateTime now = LocalDateTime.now(clock);
        IssuedPin restoredPin = null;
        if (student.isConsentWithdrawn()) {
            restoredPin = issuePin(storeId);
            student.restoreConsent(restoredPin, now);
            savePinHolder(student);
        } else {
            student.requireActive();
        }
        consentRepository.save(StudentConsent.paperGrant(student, request.guardianName(),
                userService.getReference(userId), request.evidenceNote(), now));
        return toDetail(student, restoredPin == null ? null : restoredPin.pin());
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
        events.publishEvent(new StudentDeactivatedEvent(student.getId()));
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
        events.publishEvent(new StudentDeactivatedEvent(student.getId()));
        return toDetail(student);
    }

    /**
     * 연결된 학부모의 앱 동의 (서면 동의의 보강). 수강 중인 학생만, 지금 문안 버전으로만.
     * 이 보호자가 지금 문안으로 이미 동의했고 그 뒤 철회가 없으면 N001. 보호자 확인은 부르는 쪽(보호자 도메인)이 한다
     */
    @Transactional
    public void grantByGuardian(Long storeId, Long studentId, Long guardianUserId, String consentVersion) {
        if (!ConsentForm.CURRENT_VERSION.equals(consentVersion)) {
            throw new BusinessException(ErrorCode.CONSENT_VERSION_OUTDATED);
        }
        Student student = lockStudent(storeId, studentId);
        student.requireActive();
        if (latestAppGrant(studentId, guardianUserId)
                .filter(c -> ConsentForm.CURRENT_VERSION.equals(c.getConsentVersion())).isPresent()) {
            throw new BusinessException(ErrorCode.CONSENT_ALREADY_GRANTED);
        }
        consentRepository.save(StudentConsent.appGrant(student, userService.getReference(guardianUserId),
                LocalDateTime.now(clock)));
    }

    /**
     * 연결된 학부모의 앱 철회: 즉시 사용 중지(PIN 삭제·수강 종료·생년월일 비움)하고, 파기는 유예 뒤
     * ({@link #APP_WITHDRAWAL_GRACE_DAYS}일). 퇴원한 학생도 철회할 수 있다
     */
    @Transactional
    public void withdrawByGuardian(Long storeId, Long studentId, Long guardianUserId) {
        Student student = lockStudent(storeId, studentId);
        LocalDateTime now = LocalDateTime.now(clock);
        student.withdrawConsent(now, APP_WITHDRAWAL_GRACE_DAYS);
        consentRepository.save(StudentConsent.appWithdraw(student, userService.getReference(guardianUserId), now));
        endEnrollments(student, now.toLocalDate());
        events.publishEvent(new StudentDeactivatedEvent(student.getId()));
    }

    /** 이 보호자의 앱 동의가 아직 유효한가: 가장 최근 동의·철회 기록이 이 보호자의 앱 동의일 때 그 기록 */
    public Optional<StudentConsent> latestAppGrant(Long studentId, Long guardianUserId) {
        List<StudentConsent> consents = academyConsents(studentId);
        Optional<StudentConsent> mine = consents.reversed().stream()
                .filter(c -> c.getKind() == ConsentKind.GRANT && c.getMethod() == ConsentMethod.APP
                        && c.getGuardianUser().getId().equals(guardianUserId))
                .findFirst();
        Optional<StudentConsent> lastWithdrawal = consents.reversed().stream()
                .filter(c -> c.getKind() == ConsentKind.WITHDRAW).findFirst();
        return mine.filter(g -> lastWithdrawal.isEmpty() || isAfter(g, lastWithdrawal.get()));
    }

    /**
     * 보호자 피드: 자녀의 철회 기록 (after 뒤, 최근 것부터, (시각, id)가 (before, beforeId)보다 앞).
     * 보는 사람(viewerId)이 앱에서 직접 한 철회는 빼고 같은 자녀의 다른 보호자에게만 알린다
     */
    public List<StudentConsent> findWithdrawals(Long studentId, Long viewerId, LocalDateTime after,
                                                LocalDateTime before, Long beforeId, int limit) {
        return consentRepository.findWithdrawalsBetween(studentId, viewerId, after, before, beforeId,
                PageRequest.of(0, limit));
    }

    public long countWithdrawalsAfter(Long studentId, Long viewerId, LocalDateTime after) {
        return consentRepository.countWithdrawalsAfter(studentId, viewerId, after);
    }

    /**
     * 만 14세 이상 학생의 학생 계정 동의(APP_SELF)를 남긴다. 학원 동의 상태는 바뀌지 않는다.
     * 학생 확인·잠금은 부르는 쪽(학생 계정 도메인)이 한다
     */
    @Transactional
    public void recordSelfAccountConsent(Student student, Long selfUserId, String accountConsentVersion,
                                         Long ageConfirmedById) {
        consentRepository.save(StudentConsent.appSelf(student, userService.getReference(selfUserId),
                accountConsentVersion, userService.getReference(ageConfirmedById), LocalDateTime.now(clock)));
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

    /**
     * 학원을 모르는 채로 학생 행을 잠근다 (보호자의 학생 계정 생성·삭제). 권한 확인보다 먼저 불러야 한다:
     * 학생 엔티티가 이미 영속 컨텍스트에 있으면 잠금 조회가 DB의 최신 값으로 덮어쓰지 않는다. 없으면 empty
     */
    @Transactional
    public Optional<Student> lockStudentById(Long studentId) {
        return studentRepository.findByIdForUpdate(studentId);
    }

    /** 이 학생 계정(로그인한 CHILD 사용자)이 연결된 학생. 연결이 없으면 empty */
    public Optional<Student> findByAccountUser(Long userId) {
        return studentRepository.findByUserId(userId);
    }

    /**
     * 학생 본인의 계정 관리: 계정이 연결된 학생 행을 잠근다 (계정을 읽기 전에 부른다). 연결이 없으면 empty.
     * user_id(보조 인덱스)로 잠그면 원장 해제(기본 키로 잠근 뒤 user_id를 비운다)와 인덱스 잠금 순서가 엇갈려 교착된다.
     * 그래서 id만 잠금 없이 읽고 기본 키로 잠근 뒤, 그 사이 연결이 풀리지 않았는지 다시 본다
     */
    @Transactional
    public Optional<Student> lockByAccountUser(Long userId) {
        return studentRepository.findIdByUserId(userId)
                .flatMap(studentRepository::findByIdForUpdate)
                .filter(student -> student.hasAccount() && student.getUser().getId().equals(userId));
    }

    /** 여러 학생 행을 id 순으로 잠근다 (학생 월 마감) */
    @Transactional
    public List<Student> lockStudentEntities(Long storeId, Collection<Long> studentIds) {
        return studentIds.isEmpty() ? List.of() : studentRepository.findAllForUpdate(storeId, studentIds);
    }

    /** 학생 파기 배치 대상 (파기 예정일 &lt; today) */
    public List<PurgeTarget> findPurgeTargets(LocalDate today) {
        return studentRepository.findPurgeTargets(today);
    }

    /**
     * 학생 파기 배치 0단계: 학생 행을 잠그고 아직 파기 대상인지 다시 본다.
     * 이미 지워졌거나(다시 돈 배치) 그 사이 서면 동의로 되살아났으면 empty
     */
    @Transactional
    public Optional<Student> lockForPurge(Long studentId, LocalDate today) {
        return studentRepository.findByIdForUpdate(studentId).filter(s -> !s.isRetainedOn(today));
    }

    /** 학생 파기 배치 6단계: 수강 기록 */
    @Transactional
    public void deleteEnrollmentsOf(Long studentId) {
        enrollmentRepository.deleteAllOfStudent(studentId);
    }

    /**
     * 학생 파기 배치 8·9단계: 동의를 철회한 학생이면 마지막 철회 기록에서 익명 기록을 남기고(결정 23),
     * 동의 기록과 학생 행을 지운다. 퇴원 뒤 보관 기간이 끝난 학생은 익명 기록이 없다
     */
    @Transactional
    public void purgeConsentsAndStudent(Long studentId, Long storeId, boolean consentWithdrawn, LocalDateTime now) {
        if (consentWithdrawn) {
            StudentConsent withdrawal = academyConsents(studentId).reversed().stream()
                    .filter(c -> c.getKind() == ConsentKind.WITHDRAW)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("철회한 학생에 철회 기록이 없다"));
            withdrawalRecordRepository.saveAndFlush(ConsentWithdrawalRecord.of(withdrawal, storeId, now));
        }
        consentRepository.deleteAllOfStudent(studentId);
        studentRepository.deletePurged(studentId);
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
        return toDetail(student, null);
    }

    private StudentDetailResponse toDetail(Student student, String newPin) {
        List<StudentConsent> consents = academyConsents(student.getId());
        return new StudentDetailResponse(toResponse(student), consents.stream().map(ConsentResponse::from).toList(),
                coversBirthDate(consents), newPin);
    }

    private boolean birthDateConsented(Student student) {
        return coversBirthDate(academyConsents(student.getId()));
    }

    // 학원 동의서 기록만 (시간순). 학생 계정 동의(APP_SELF)는 학원 동의 상태·이력·생년월일 동의 판단에 섞지 않는다
    private List<StudentConsent> academyConsents(Long studentId) {
        return consentRepository.findByStudentIdOrderByOccurredAtAscIdAsc(studentId).stream()
                .filter(StudentConsent::isAcademyConsent)
                .toList();
    }

    private static boolean isAfter(StudentConsent a, StudentConsent b) {
        int byTime = a.getOccurredAt().compareTo(b.getOccurredAt());
        return byTime > 0 || (byTime == 0 && a.getId() > b.getId());
    }

    // 가장 최근 동의(GRANT) 기록의 문안 버전이 생년월일을 포함하는가
    private static boolean coversBirthDate(List<StudentConsent> consents) {
        return consents.reversed().stream()
                .filter(c -> c.getKind() == ConsentKind.GRANT)
                .findFirst()
                .map(c -> ConsentForm.coversBirthDate(c.getConsentVersion()))
                .orElse(false);
    }

    // 다른 학원의 학생이면 존재를 드러내지 않도록 404. 보관 기간이 끝난 학생도 이미 파기된 것으로 보고 404
    private Student getStudentOf(Long storeId, Long studentId) {
        return studentRepository.findByIdAndStoreId(studentId, storeId)
                .filter(s -> s.isRetainedOn(LocalDate.now(clock)))
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_NOT_FOUND));
    }

    private Student lockStudent(Long storeId, Long studentId) {
        return studentRepository.findByIdAndStoreIdForUpdate(studentId, storeId)
                .filter(s -> s.isRetainedOn(LocalDate.now(clock)))
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_NOT_FOUND));
    }
}
