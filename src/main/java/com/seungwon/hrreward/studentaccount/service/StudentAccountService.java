package com.seungwon.hrreward.studentaccount.service;

import com.seungwon.hrreward.auth.service.SessionService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.global.ratelimit.FailureAttempt;
import com.seungwon.hrreward.global.ratelimit.RateLimitPolicy;
import com.seungwon.hrreward.global.ratelimit.RateLimiter;
import com.seungwon.hrreward.global.ratelimit.RateLimiter.Limit;
import com.seungwon.hrreward.guardian.domain.LinkCode;
import com.seungwon.hrreward.guardian.dto.response.LinkCodeIssuedResponse;
import com.seungwon.hrreward.guardian.repository.LinkCodeTarget;
import com.seungwon.hrreward.guardian.service.GuardianAuthService;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.StudentDeactivatedEvent;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentaccount.domain.ChildAccountGuardian;
import com.seungwon.hrreward.studentaccount.domain.StudentAccountConsentText;
import com.seungwon.hrreward.studentaccount.domain.StudentAccountLinkCode;
import com.seungwon.hrreward.studentaccount.dto.request.StudentAccountCreateRequest;
import com.seungwon.hrreward.studentaccount.dto.request.StudentAccountSignupRequest;
import com.seungwon.hrreward.studentaccount.dto.response.AcademyStudentAccountResponse;
import com.seungwon.hrreward.studentaccount.dto.response.StudentAccountConsentFormResponse;
import com.seungwon.hrreward.studentaccount.dto.response.StudentAccountResponse;
import com.seungwon.hrreward.studentaccount.dto.response.StudentAccountSignupResponse;
import com.seungwon.hrreward.studentaccount.dto.response.TemporaryPasswordResponse;
import com.seungwon.hrreward.studentaccount.repository.ChildAccountGuardianRepository;
import com.seungwon.hrreward.studentaccount.repository.StudentAccountLinkCodeRepository;
import com.seungwon.hrreward.user.domain.ChildOrigin;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * 학생 계정(CHILD) 만들기·관리 (설계 academy.md 3.7·6.5, 결정 4·8).
 * - GUARDIAN 계정: 만 14세 미만 자녀를 보호자가 만든다. 그 자녀에 활성 연결된 보호자 누구나 재설정·정지·삭제, 원장은 해제
 * - SELF 계정: 만 14세 이상 학생이 원장이 발급한 학생 연결 코드로 직접 만든다. 원장이 임시 비밀번호 재설정·해제, 보호자는 조회만
 * 잠금 순서는 언제나 학생 행 → 코드 행 (보호자 연결 코드와 같다). 한 학생에 계정 1개는 학생 행 잠금 + students.user_id UNIQUE로 지킨다.
 * 코드·비밀번호 원문은 응답에만 있고 로그·예외 메시지에 남기지 않는다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StudentAccountService {

    private static final String TEMPORARY_PASSWORD_ALPHABET =
            "23456789ABCDEFGHJKMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz";
    private static final int TEMPORARY_PASSWORD_LENGTH = 12;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StudentAccountLinkCodeRepository codeRepository;
    private final ChildAccountGuardianRepository childAccountGuardianRepository;
    private final GuardianAuthService guardianAuth;
    private final StudentService studentService;
    private final StoreService storeService;
    private final UserService userService;
    private final SessionService sessionService;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    // ---------------- 보호자 ----------------

    /** 자녀의 학생 계정 (없으면 empty). SELF 계정도 보이지만 manageable=false */
    public Optional<StudentAccountResponse> getForGuardian(Long guardianId, Long studentId) {
        Student student = guardianAuth.requireViewable(guardianId, studentId).getStudent();
        return Optional.ofNullable(student.getUser()).map(StudentAccountResponse::from);
    }

    /** 보호자용 학생 계정 안내·동의 문안 (연결된 자녀 화면에서) */
    public StudentAccountConsentFormResponse getGuardianConsentForm(Long guardianId, Long studentId) {
        guardianAuth.requireViewable(guardianId, studentId);
        return StudentAccountConsentFormResponse.from(StudentAccountConsentText.GUARDIAN);
    }

    /**
     * 보호자가 만 14세 미만 자녀의 학생 계정을 만든다 (생년월일이 없으면 미만으로 본다). 수강 중인 자녀만.
     * 로그인 ID 중복(L003)은 보호자별로 따로 센다 (남의 ID 알아내기 방지). 한도를 넘으면 그 보호자의 생성이 잠시 429.
     * 두 보호자가 동시에 만들면 학생 행 잠금으로 줄을 세워 하나만 만들어지고 나머지는 L002
     */
    @Transactional
    public StudentAccountResponse createByGuardian(Long guardianId, Long studentId, StudentAccountCreateRequest request) {
        if (!StudentAccountConsentText.GUARDIAN.version().equals(request.consentVersion())) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_CONSENT_OUTDATED);
        }
        FailureAttempt loginIdTaken = rateLimiter.beginFailureAttempt(
                new Limit(RateLimitPolicy.STUDENT_ACCOUNT_CREATE_LOGIN_ID_TAKEN_USER, String.valueOf(guardianId)));
        return countOnly(loginIdTaken, ErrorCode.LOGIN_ID_DUPLICATED, () -> {
            Student student = lockThenRequireViewable(guardianId, studentId);
            student.requireActive();
            if (student.hasAccount()) {
                throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_EXISTS);
            }
            if (!student.isUnder14(LocalDate.now(clock))) {
                throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_AGE_MISMATCH);
            }
            User account = userService.createStudentAccount(request.loginId(), request.password(), student.getName(),
                    ChildOrigin.GUARDIAN);
            student.linkAccount(account);
            childAccountGuardianRepository.save(ChildAccountGuardian.agree(account,
                    userService.getReference(guardianId), student, StudentAccountConsentText.GUARDIAN.version(),
                    LocalDateTime.now(clock)));
            return StudentAccountResponse.from(account);
        });
    }

    /** 보호자가 만든 계정의 비밀번호를 새로 정하고 학생 기기를 모두 로그아웃시킨다 */
    @Transactional
    public void resetByGuardian(Long guardianId, Long studentId, String password) {
        User account = guardianManagedAccount(guardianId, studentId);
        userService.resetStudentPassword(account.getId(), password);
        sessionService.endAllSessions(account.getId());
    }

    @Transactional
    public void suspendByGuardian(Long guardianId, Long studentId) {
        User account = guardianManagedAccount(guardianId, studentId);
        userService.suspendStudentAccount(account.getId());
        sessionService.endAllSessions(account.getId());
    }

    @Transactional
    public void resumeByGuardian(Long guardianId, Long studentId) {
        userService.resumeStudentAccount(guardianManagedAccount(guardianId, studentId).getId());
    }

    /** 삭제 = 연결 해제 + 익명화. 동의를 철회한 자녀도 (연결만 돼 있으면) 지울 수 있다 */
    @Transactional
    public void deleteByGuardian(Long guardianId, Long studentId) {
        studentService.lockStudentById(studentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHILD_NOT_FOUND));
        Student student = guardianAuth.requireLinked(guardianId, studentId).getStudent();
        requireOrigin(requireAccount(student), ChildOrigin.GUARDIAN);
        removeAccount(student);
    }

    // 학생 행을 먼저 잠그고(최신 값) 보호자 권한을 본다. 없는 학생·연결 안 된 보호자 모두 404 (G003)
    private Student lockThenRequireViewable(Long guardianId, Long studentId) {
        studentService.lockStudentById(studentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHILD_NOT_FOUND));
        return guardianAuth.requireViewable(guardianId, studentId).getStudent();
    }

    /**
     * 보호자가 관리할 수 있는 계정: 조회 가능한 자녀의, 보호자가 만든 계정. 학생 행을 먼저 잠근다:
     * 잠그지 않고 계정을 읽으면 원장 해제(익명화)와 겹칠 때 변경 감지의 전체 컬럼 UPDATE가 낡은 값(ACTIVE·로그인 ID·이름)을
     * 되써서 지운 계정이 되살아난다. 잠그면 해제와 줄을 서고, 해제가 먼저면 계정이 없어 L006
     */
    private User guardianManagedAccount(Long guardianId, Long studentId) {
        Student student = lockThenRequireViewable(guardianId, studentId);
        return requireOrigin(requireAccount(student), ChildOrigin.GUARDIAN);
    }

    // ---------------- 원장·실장 ----------------

    public AcademyStudentAccountResponse getForAcademy(Long storeId, Long studentId) {
        storeService.requireAcademy(storeId);
        Student student = studentService.getStudentEntity(storeId, studentId);
        return new AcademyStudentAccountResponse(AcademyStudentAccountResponse.Account.from(student.getUser()),
                AcademyStudentAccountResponse.ActiveCode.of(codeRepository.findOpen(studentId).orElse(null),
                        LocalDateTime.now(clock)));
    }

    /**
     * 학생 연결 코드 발급. 원장·실장이 만 14세 이상을 확인했다는 체크가 요청에서 필수(검증은 DTO).
     * 수강 중이고 계정이 없는 학생만. 생년월일이 있는데 만 14세 미만이면 L005 (보호자가 만들어야 한다).
     * 쓰지 않은 이전 코드(만료된 것 포함)는 폐기하고 새로 만든다
     */
    @Transactional
    public LinkCodeIssuedResponse issueCode(Long storeId, Long studentId, Long managerId) {
        storeService.requireAcademy(storeId);
        Student student = studentService.lockStudentEntity(storeId, studentId);
        student.requireActive();
        if (student.hasAccount()) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_EXISTS);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        if (student.getBirthDate() != null && student.isUnder14(now.toLocalDate())) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_AGE_MISMATCH);
        }
        revokeOpenCode(studentId, now);
        String code = LinkCode.random();
        StudentAccountLinkCode issued = codeRepository.save(
                StudentAccountLinkCode.issue(student, code, userService.getReference(managerId), now));
        return new LinkCodeIssuedResponse(code, issued.getExpiresAt());
    }

    @Transactional
    public void revokeActiveCode(Long storeId, Long studentId) {
        storeService.requireAcademy(storeId);
        studentService.lockStudentEntity(storeId, studentId);
        revokeOpenCode(studentId, LocalDateTime.now(clock));
    }

    /** 학생 본인이 만든 계정(SELF)의 임시 비밀번호 재설정. 보호자가 만든 계정은 보호자가 관리한다(L004) */
    @Transactional
    public TemporaryPasswordResponse resetByAcademy(Long storeId, Long studentId) {
        storeService.requireAcademy(storeId);
        Student student = studentService.lockStudentEntity(storeId, studentId);
        User account = requireOrigin(requireAccount(student), ChildOrigin.SELF);
        String temporary = temporaryPassword();
        userService.resetStudentPassword(account.getId(), temporary);
        sessionService.endAllSessions(account.getId());
        return new TemporaryPasswordResponse(temporary);
    }

    /** 원장·실장이 학생 계정 연결을 해제한다 (GUARDIAN·SELF 모두): 연결 해제 + 익명화 */
    @Transactional
    public void unlinkByAcademy(Long storeId, Long studentId) {
        storeService.requireAcademy(storeId);
        Student student = studentService.lockStudentEntity(storeId, studentId);
        requireAccount(student);
        removeAccount(student);
    }

    // ---------------- 학생 본인 가입 (공개) ----------------

    /**
     * 만 14세 이상 학생이 학생 연결 코드로 SELF 계정을 만든다. 확인 순서(유효한 코드 없이는 로그인 ID 존재 여부가 드러나지 않게):
     * 1) 코드(없음·만료·사용·폐기) → 2) 학생 수강 중 — 둘 다 같은 L001이고 IP별로 센다
     * 3) 이미 계정 있음 L002 → 4) 로그인 ID 중복 L003 — 코드 실패로는 세지 않고, L003만 코드+IP별로 따로 센다
     */
    @Transactional
    public StudentAccountSignupResponse signUpWithCode(StudentAccountSignupRequest request, String clientIp) {
        if (!StudentAccountConsentText.SELF.version().equals(request.consentVersion())) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_CONSENT_OUTDATED);
        }
        FailureAttempt codeFailure = rateLimiter.beginFailureAttempt(
                new Limit(RateLimitPolicy.STUDENT_ACCOUNT_SIGNUP_FAILURE_IP, clientIp));
        LockedCode locked = countOnly(codeFailure, ErrorCode.STUDENT_ACCOUNT_CODE_INVALID,
                () -> lockUsableCode(request.code()));

        Student student = locked.student();
        if (student.hasAccount()) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_EXISTS);
        }
        FailureAttempt loginIdTaken = rateLimiter.beginFailureAttempt(new Limit(
                RateLimitPolicy.STUDENT_ACCOUNT_SIGNUP_LOGIN_ID_TAKEN_CODE_IP, locked.code().getCodeHash() + "|" + clientIp));
        User account = countOnly(loginIdTaken, ErrorCode.LOGIN_ID_DUPLICATED, () -> userService.createStudentAccount(
                request.loginId(), request.password(), student.getName(), ChildOrigin.SELF));

        locked.code().use(account, LocalDateTime.now(clock));
        student.linkAccount(account);
        studentService.recordSelfAccountConsent(student, account.getId(), StudentAccountConsentText.SELF.version(),
                locked.code().getCreatedBy().getId());
        return new StudentAccountSignupResponse(account.getId(), account.getLoginId());
    }

    private record LockedCode(Student student, StudentAccountLinkCode code) {
    }

    private LockedCode lockUsableCode(String input) {
        String normalized = LinkCode.normalize(input);
        if (!LinkCode.isWellFormed(normalized)) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_CODE_INVALID);
        }
        LinkCodeTarget target = codeRepository.findTargetByCodeHash(LinkCode.hash(normalized))
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_ACCOUNT_CODE_INVALID));
        Student student = studentService.lockStudentEntity(target.storeId(), target.studentId());
        StudentAccountLinkCode code = codeRepository.findByIdForUpdate(target.codeId())
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_ACCOUNT_CODE_INVALID));
        if (!code.isUsable(LocalDateTime.now(clock)) || !student.isActive()) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_CODE_INVALID);
        }
        return new LockedCode(student, code);
    }

    // ---------------- 학생 본인 ----------------

    /**
     * 학생 본인이 만든 계정(SELF)의 비밀번호 변경. 보호자가 만든 계정은 보호자가 관리한다(L004).
     * 성공하면 지금 기기를 포함해 모든 기기에서 로그아웃 (기존 비밀번호 재설정과 같다)
     */
    @Transactional
    public void changePasswordBySelf(Long userId, String currentPassword, String newPassword) {
        withSelfConfirmed(userId, currentPassword, (student, account) -> {
            userService.resetStudentPassword(account.getId(), newPassword);
            sessionService.endAllSessions(account.getId());
        });
    }

    /** 학생 본인이 만든 계정(SELF) 삭제 = 연결 해제 + 익명화 + 모든 기기 로그아웃 (원장 해제와 같다) */
    @Transactional
    public void deleteBySelf(Long userId, String password) {
        withSelfConfirmed(userId, password, (student, account) -> removeAccount(student));
    }

    /**
     * 학생 행을 먼저 잠그고(원장 해제·파기와 줄을 선다, 보호자 관리와 같은 이유) SELF 계정인지, 현재 비밀번호가 맞는지 본다.
     * 현재 비밀번호가 틀린 것(L008)만 사용자별로 센다. 계정 연결이 이미 풀렸으면 L006
     */
    private void withSelfConfirmed(Long userId, String password, BiConsumer<Student, User> action) {
        FailureAttempt mismatch = rateLimiter.beginFailureAttempt(
                new Limit(RateLimitPolicy.STUDENT_SELF_PASSWORD_FAILURE_USER, String.valueOf(userId)));
        countOnly(mismatch, ErrorCode.STUDENT_PASSWORD_MISMATCH, () -> {
            Student student = studentService.lockByAccountUser(userId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_ACCOUNT_NOT_FOUND));
            User account = requireOrigin(requireAccount(student), ChildOrigin.SELF);
            if (!userService.matchesStudentPassword(account.getId(), password)) {
                throw new BusinessException(ErrorCode.STUDENT_PASSWORD_MISMATCH);
            }
            action.accept(student, account);
            return null;
        });
    }

    // ---------------- 퇴원·철회·파기 ----------------

    /** 퇴원·동의 철회: 쓰지 않은 학생 연결 코드를 바로 폐기한다 (같은 트랜잭션). 계정은 파기 때 익명화 */
    @EventListener
    @Transactional
    public void onStudentDeactivated(StudentDeactivatedEvent event) {
        revokeOpenCode(event.studentId(), LocalDateTime.now(clock));
    }

    /**
     * 학생 파기 배치: 학생 계정 연결을 풀고 익명화한 뒤, 학생 연결 코드와 법정대리인 동의 기록을 지운다.
     * 잠근 학생 엔티티가 영속 상태일 때(다른 파기 단계의 쿼리 삭제가 컨텍스트를 비우기 전에) 불러야 한다
     */
    @Transactional
    public void deleteAllOfStudent(Student student) {
        if (student.hasAccount()) {
            removeAccount(student);
        }
        codeRepository.deleteAllOfStudent(student.getId());
        childAccountGuardianRepository.deleteAllOfStudent(student.getId());
    }

    // ---------------- 공통 ----------------

    private static User requireAccount(Student student) {
        if (!student.hasAccount()) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_NOT_FOUND);
        }
        return student.getUser();
    }

    private static User requireOrigin(User account, ChildOrigin origin) {
        if (account.getChildOrigin() != origin) {
            throw new BusinessException(ErrorCode.STUDENT_ACCOUNT_NOT_MANAGEABLE);
        }
        return account;
    }

    // 연결 해제 + 익명화(로그인 ID 비움 → 다시 쓸 수 있음) + 학생 기기 로그아웃
    private void removeAccount(Student student) {
        Long accountId = student.getUser().getId();
        student.unlinkAccount();
        userService.anonymizeStudentAccount(accountId);
        sessionService.endAllSessions(accountId);
    }

    // 새 코드를 넣기 전에 이전 코드 폐기를 DB에 먼저 반영한다 (학생당 미사용 1개 UNIQUE)
    private void revokeOpenCode(Long studentId, LocalDateTime now) {
        codeRepository.findOpen(studentId).ifPresent(open -> {
            open.revoke(now);
            codeRepository.flush();
        });
    }

    private static String temporaryPassword() {
        char[] chars = new char[TEMPORARY_PASSWORD_LENGTH];
        for (int i = 0; i < chars.length; i++) {
            chars[i] = TEMPORARY_PASSWORD_ALPHABET.charAt(RANDOM.nextInt(TEMPORARY_PASSWORD_ALPHABET.length()));
        }
        return new String(chars);
    }

    /**
     * 실패만 세는 제한: 시작할 때 1회로 세어 둔 것을, 정한 에러로 끝났을 때만 남기고 나머지(성공·다른 실패)는 되돌린다
     */
    private static <T> T countOnly(FailureAttempt attempt, ErrorCode counted, Supplier<T> action) {
        T result;
        try {
            result = action.get();
        } catch (BusinessException e) {
            if (e.getErrorCode() != counted) {
                attempt.notCounted();
            }
            throw e;
        } catch (RuntimeException e) {
            attempt.notCounted();
            throw e;
        }
        attempt.succeeded();
        return result;
    }
}
