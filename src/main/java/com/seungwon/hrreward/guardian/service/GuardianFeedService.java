package com.seungwon.hrreward.guardian.service;

import com.seungwon.hrreward.guardian.domain.GuardianLink;
import com.seungwon.hrreward.guardian.dto.response.GuardianFeedResponse;
import com.seungwon.hrreward.guardian.dto.response.GuardianFeedResponse.Item;
import com.seungwon.hrreward.guardian.dto.response.GuardianFeedResponse.Type;
import com.seungwon.hrreward.guardian.repository.GuardianLinkRepository;
import com.seungwon.hrreward.student.domain.ConsentMethod;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentattendance.domain.StudentVisit;
import com.seungwon.hrreward.studentattendance.service.StudentAttendanceQueryService;
import com.seungwon.hrreward.studentpoint.domain.LedgerType;
import com.seungwon.hrreward.studentpoint.domain.PointLedgerEntry;
import com.seungwon.hrreward.studentpoint.service.StudentPointService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 보호자 앱 안 알림 (설계 6.4): 별도 테이블 없이 방문·포인트 원장·동의 기록에서 만든다.
 * 등원·하원·포인트는 볼 수 있는 자녀(수강 중·퇴원 뒤 보관 중)만, 동의 철회는 연결된 자녀 모두
 * (다른 보호자가 앱에서 철회했거나 학원에 서면으로 철회한 것도 알린다).
 * 안 읽음 = 연결별로 마지막으로 본 시각(본 적 없으면 연결한 시각) 뒤의 일
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class GuardianFeedService {

    static final int PAGE_SIZE = 30;
    // before가 없으면 가장 최근부터 (시각 비교의 상한만 둔다. DATETIME 최댓값 안쪽)
    private static final LocalDateTime LATEST = LocalDateTime.of(9999, 12, 31, 0, 0);

    private final GuardianLinkRepository linkRepository;
    private final StudentService studentService;
    private final StudentAttendanceQueryService attendanceQueryService;
    private final StudentPointService pointService;
    private final Clock clock;

    /**
     * 최근 것부터 {@value #PAGE_SIZE}개. 종류마다 before보다 앞의 최근 {@value #PAGE_SIZE}+1개를 읽어 합친 뒤 자른다
     * (종류별로 정렬해 읽으므로 합친 결과의 앞 {@value #PAGE_SIZE}개는 빠짐이 없고, 하나 더 있으면 다음 쪽이 있다)
     *
     * @param before 비우면 가장 최근부터
     */
    public GuardianFeedResponse getFeed(Long userId, LocalDateTime before) {
        List<GuardianLink> links = linkRepository.findActiveByUser(userId);
        LocalDateTime until = before == null ? LATEST : before;
        int fetch = PAGE_SIZE + 1;
        Map<Long, GuardianLink> byStudent = links.stream()
                .collect(Collectors.toMap(l -> l.getStudent().getId(), Function.identity()));
        List<Long> viewable = links.stream()
                .filter(l -> GuardianAuthService.isViewable(l.getStudent().getStatus()))
                .map(l -> l.getStudent().getId()).toList();

        List<Item> items = new ArrayList<>();
        for (StudentVisit v : attendanceQueryService.findCheckInsBefore(viewable, until, fetch)) {
            items.add(item(Type.CHECK_IN, byStudent.get(v.getStudent().getId()), v.getEffectiveCheckInAt(),
                    null, null, null, null));
        }
        for (StudentVisit v : attendanceQueryService.findCheckOutsBefore(viewable, until, fetch)) {
            items.add(item(Type.CHECK_OUT, byStudent.get(v.getStudent().getId()), v.getEffectiveCheckOutAt(),
                    null, null, null, null));
        }
        for (PointLedgerEntry e : pointService.findEntriesBefore(viewable, until, fetch)) {
            items.add(item(Type.POINTS, byStudent.get(e.getStudent().getId()), e.getCreatedAt(),
                    e.getAmount(), e.getType(), e.getMemo(), null));
        }
        studentService.findWithdrawalsBefore(byStudent.keySet(), until, fetch).forEach(c ->
                items.add(item(Type.CONSENT_WITHDRAWN, byStudent.get(c.getStudent().getId()), c.getOccurredAt(),
                        null, null, null, c.getMethod())));

        items.sort(Comparator.comparing(Item::occurredAt).reversed());
        List<Item> page = items.size() > PAGE_SIZE ? items.subList(0, PAGE_SIZE) : items;
        LocalDateTime next = items.size() > PAGE_SIZE ? page.getLast().occurredAt() : null;
        long unread = links.stream().mapToLong(this::unreadCount).sum();
        return new GuardianFeedResponse(List.copyOf(page), unread, next);
    }

    /** 피드를 지금까지 읽었다 (모든 자녀) */
    @Transactional
    public void markSeen(Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        linkRepository.findActiveByUser(userId).forEach(l -> l.markSeen(now));
    }

    /** 이 연결에서 안 읽은 일 수 */
    public long unreadCount(GuardianLink link) {
        Long studentId = link.getStudent().getId();
        LocalDateTime after = link.seenUntil();
        long withdrawals = studentService.countWithdrawalsAfter(studentId, after);
        if (!GuardianAuthService.isViewable(link.getStudent().getStatus())) {
            return withdrawals;
        }
        return withdrawals + attendanceQueryService.countVisitEventsAfter(studentId, after)
                + pointService.countEntriesAfter(studentId, after);
    }

    private static Item item(Type type, GuardianLink link, LocalDateTime at, Integer amount,
                             LedgerType ledgerType, String memo, ConsentMethod method) {
        return new Item(type, link.getStudent().getId(), link.getStudent().getName(), at, amount, ledgerType, memo,
                method, at.isAfter(link.seenUntil()));
    }
}
