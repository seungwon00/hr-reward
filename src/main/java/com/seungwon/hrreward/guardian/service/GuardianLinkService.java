package com.seungwon.hrreward.guardian.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.global.ratelimit.FailureAttempt;
import com.seungwon.hrreward.global.ratelimit.RateLimitPolicy;
import com.seungwon.hrreward.global.ratelimit.RateLimiter;
import com.seungwon.hrreward.global.ratelimit.RateLimiter.Limit;
import com.seungwon.hrreward.guardian.domain.GuardianLink;
import com.seungwon.hrreward.guardian.domain.LinkCode;
import com.seungwon.hrreward.guardian.domain.StudentLinkCode;
import com.seungwon.hrreward.guardian.dto.response.LinkCodeIssuedResponse;
import com.seungwon.hrreward.guardian.dto.response.StudentGuardiansResponse;
import com.seungwon.hrreward.guardian.repository.GuardianLinkRepository;
import com.seungwon.hrreward.guardian.repository.LinkCodeTarget;
import com.seungwon.hrreward.guardian.repository.StudentLinkCodeRepository;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.StudentDeactivatedEvent;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 보호자 연결 (설계 3.6·7.3). 원장·실장이 학생별 연결 코드를 발급하고, 학부모가 코드를 입력하면 바로 연결된다(결정 7).
 * 잠금 순서는 언제나 학생 행 → 코드 행 (발급과 연결이 서로 기다리다 교착되지 않게).
 * 코드 원문은 발급 응답에만 있고 로그·예외 메시지에 남기지 않는다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class GuardianLinkService {

    /** 학생당 활성 보호자 연결 최대 수 */
    public static final int MAX_GUARDIANS = 4;

    private final GuardianLinkRepository linkRepository;
    private final StudentLinkCodeRepository codeRepository;
    private final GuardianAuthService guardianAuth;
    private final StudentService studentService;
    private final StoreService storeService;
    private final UserService userService;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    /**
     * 연결 코드 발급 (MANAGER 이상). 수강 중인 학생만, 활성 연결이 4개면 G004.
     * 쓰지 않은 이전 코드(만료된 것 포함)는 폐기하고 새로 만든다 — 학생당 미사용 코드 1개
     */
    @Transactional
    public LinkCodeIssuedResponse issueCode(Long storeId, Long studentId, Long managerId) {
        storeService.requireAcademy(storeId);
        Student student = studentService.lockStudentEntity(storeId, studentId);
        student.requireActive();
        if (linkRepository.findActiveByStudent(studentId).size() >= MAX_GUARDIANS) {
            throw new BusinessException(ErrorCode.GUARDIAN_LIMIT_EXCEEDED);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        revokeOpenCode(studentId, now);
        String code = LinkCode.random();
        StudentLinkCode issued = codeRepository.save(
                StudentLinkCode.issue(student, code, userService.getReference(managerId), now));
        return new LinkCodeIssuedResponse(code, issued.getExpiresAt());
    }

    /** 쓰지 않은 연결 코드를 폐기 (없으면 아무 일도 없다) */
    @Transactional
    public void revokeActiveCode(Long storeId, Long studentId) {
        storeService.requireAcademy(storeId);
        studentService.lockStudentEntity(storeId, studentId);
        revokeOpenCode(studentId, LocalDateTime.now(clock));
    }

    /** 원장·실장 화면: 연결된 보호자와 쓰지 않은 코드 */
    public StudentGuardiansResponse getGuardians(Long storeId, Long studentId) {
        storeService.requireAcademy(storeId);
        studentService.getStudentEntity(storeId, studentId);
        return new StudentGuardiansResponse(
                linkRepository.findActiveByStudent(studentId).stream().map(StudentGuardiansResponse.Guardian::from)
                        .toList(),
                StudentGuardiansResponse.ActiveCode.of(codeRepository.findOpen(studentId).orElse(null),
                        LocalDateTime.now(clock)));
    }

    /** 원장·실장이 연결을 해제 (모르는 보호자 등). 다른 학생·이미 해제한 연결이면 G005 */
    @Transactional
    public void revokeLink(Long storeId, Long studentId, Long linkId, Long managerId) {
        storeService.requireAcademy(storeId);
        studentService.getStudentEntity(storeId, studentId);
        GuardianLink link = linkRepository.findByIdAndStudentId(linkId, studentId)
                .filter(GuardianLink::isActive)
                .orElseThrow(() -> new BusinessException(ErrorCode.GUARDIAN_LINK_NOT_FOUND));
        link.revokeByAcademy(userService.getReference(managerId), LocalDateTime.now(clock));
    }

    /**
     * 학부모가 코드로 자녀를 연결한다. 실패는 없음·만료·사용됨·폐기를 구분하지 않고 G001이며,
     * G001만 사용자별·IP별로 센다(속도 제한). 이미 연결된 자녀(G002)·4명 초과(G004)는 맞는 코드라 세지 않고 코드도 쓰지 않는다
     *
     * @return 연결한 자녀 id
     */
    @Transactional
    public Long link(Long userId, String code, String clientIp) {
        // 학생 계정은 보호자가 될 수 없다 (필터도 막는다). 코드를 확인하기 전에 거부해 실패 횟수도 세지 않는다
        userService.requireStandard(userId);
        FailureAttempt attempt = rateLimiter.beginFailureAttempt(
                new Limit(RateLimitPolicy.GUARDIAN_LINK_FAILURE_USER, String.valueOf(userId)),
                new Limit(RateLimitPolicy.GUARDIAN_LINK_FAILURE_IP, clientIp));
        try {
            Long studentId = linkWithCode(userId, code);
            attempt.succeeded();
            return studentId;
        } catch (BusinessException e) {
            if (e.getErrorCode() != ErrorCode.LINK_CODE_INVALID) {
                attempt.notCounted();
            }
            throw e;
        } catch (RuntimeException e) {
            attempt.notCounted();
            throw e;
        }
    }

    /** 학부모가 스스로 연결을 끊는다 (동의 철회한 자녀도) */
    @Transactional
    public void unlink(Long userId, Long studentId) {
        guardianAuth.requireLinked(userId, studentId).revokeByGuardian(LocalDateTime.now(clock));
    }

    /** 퇴원·동의 철회: 쓰지 않은 연결 코드를 바로 폐기한다 (같은 트랜잭션) */
    @EventListener
    @Transactional
    public void onStudentDeactivated(StudentDeactivatedEvent event) {
        revokeOpenCode(event.studentId(), LocalDateTime.now(clock));
    }

    private Long linkWithCode(Long userId, String code) {
        String normalized = LinkCode.normalize(code);
        if (!LinkCode.isWellFormed(normalized)) {
            throw new BusinessException(ErrorCode.LINK_CODE_INVALID);
        }
        LinkCodeTarget target = codeRepository.findTargetByCodeHash(LinkCode.hash(normalized))
                .orElseThrow(() -> new BusinessException(ErrorCode.LINK_CODE_INVALID));
        Student student = studentService.lockStudentEntity(target.storeId(), target.studentId());
        StudentLinkCode linkCode = codeRepository.findByIdForUpdate(target.codeId())
                .orElseThrow(() -> new BusinessException(ErrorCode.LINK_CODE_INVALID));
        LocalDateTime now = LocalDateTime.now(clock);
        if (!linkCode.isUsable(now) || !student.isActive()) {
            throw new BusinessException(ErrorCode.LINK_CODE_INVALID);
        }
        if (linkRepository.findActive(student.getId(), userId).isPresent()) {
            throw new BusinessException(ErrorCode.ALREADY_LINKED);
        }
        if (linkRepository.findActiveByStudent(student.getId()).size() >= MAX_GUARDIANS) {
            throw new BusinessException(ErrorCode.GUARDIAN_LIMIT_EXCEEDED);
        }
        User guardian = userService.getReference(userId);
        linkCode.use(guardian, now);
        try {
            linkRepository.saveAndFlush(GuardianLink.link(student, guardian, now));
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.ALREADY_LINKED);
        }
        return student.getId();
    }

    // 새 코드를 넣기 전에 이전 코드 폐기를 DB에 먼저 반영한다 (학생당 미사용 1개 UNIQUE)
    private void revokeOpenCode(Long studentId, LocalDateTime now) {
        codeRepository.findOpen(studentId).ifPresent(open -> {
            open.revoke(now);
            codeRepository.flush();
        });
    }

    /** 학생 파기 배치 7단계: 그 학생의 연결 코드와 보호자 연결 전부 (해제·사용·폐기한 것 포함) */
    @Transactional
    public void deleteAllOfStudent(Long studentId) {
        codeRepository.deleteAllOfStudent(studentId);
        linkRepository.deleteAllOfStudent(studentId);
    }
}
