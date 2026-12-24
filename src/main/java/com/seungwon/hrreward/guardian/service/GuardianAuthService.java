package com.seungwon.hrreward.guardian.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.guardian.domain.GuardianLink;
import com.seungwon.hrreward.guardian.repository.GuardianLinkRepository;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.StudentStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

/**
 * 보호자 권한 (설계 4.3). 학부모는 store_members가 아니므로 @storeAuth와 아예 별개다:
 * 현재 사용자의 활성 연결이 있는 자녀만. 실패는 원인을 구분하지 않고 404(G003) — 다른 집 아이의 존재를 숨긴다.
 * {@code @PreAuthorize}로 막으면 403이 되므로 서비스에서 확인한다.
 * 보관 기간(purge_after)이 지난 자녀는 파기 배치가 아직 돌지 않았어도 이미 파기된 것으로 본다: 상세는 404, 목록·피드에서 빠진다
 */
@Service("guardianAuth")
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class GuardianAuthService {

    private final GuardianLinkRepository linkRepository;
    private final Clock clock;

    /** 이 보호자의 활성 연결 중 보관 기간이 남은 자녀 (자녀 목록·피드) */
    public List<GuardianLink> retainedLinks(Long userId) {
        LocalDate today = LocalDate.now(clock);
        return linkRepository.findActiveByUser(userId).stream()
                .filter(l -> isRetained(l.getStudent(), today))
                .toList();
    }

    /** 연결돼 있으면 (자녀 상태와 상관없이: 연결 해제는 동의 철회한 자녀도 할 수 있다) */
    public GuardianLink requireLinked(Long userId, Long studentId) {
        return linkRepository.findActive(studentId, userId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CHILD_NOT_FOUND));
    }

    /**
     * 연결돼 있고 자녀가 수강 중이거나 퇴원 뒤 보관 기간 중(파기 예정일 당일까지)일 때.
     * 동의를 철회했거나 보관 기간이 지났으면 404
     */
    public GuardianLink requireViewable(Long userId, Long studentId) {
        GuardianLink link = requireLinked(userId, studentId);
        if (!isViewable(link.getStudent().getStatus()) || !isRetained(link.getStudent(), LocalDate.now(clock))) {
            throw new BusinessException(ErrorCode.CHILD_NOT_FOUND);
        }
        return link;
    }

    /** 파기 예정이 없거나 파기 예정일이 아직 안 지났다 (당일까지 남아 있다) */
    static boolean isRetained(Student student, LocalDate today) {
        return student.getPurgeAfter() == null || !today.isAfter(student.getPurgeAfter());
    }

    static boolean isViewable(StudentStatus status) {
        return status == StudentStatus.ACTIVE || status == StudentStatus.LEFT;
    }
}
