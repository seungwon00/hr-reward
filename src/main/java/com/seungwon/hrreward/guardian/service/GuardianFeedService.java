package com.seungwon.hrreward.guardian.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.guardian.domain.GuardianLink;
import com.seungwon.hrreward.guardian.dto.response.GuardianFeedResponse;
import com.seungwon.hrreward.guardian.dto.response.GuardianFeedResponse.Item;
import com.seungwon.hrreward.guardian.dto.response.GuardianFeedResponse.Type;
import com.seungwon.hrreward.guardian.repository.GuardianLinkRepository;
import com.seungwon.hrreward.student.domain.ConsentMethod;
import com.seungwon.hrreward.student.domain.StudentConsent;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.guardian.dto.response.GuardianFeedResponse.Notice;
import com.seungwon.hrreward.studentattendance.domain.AttendanceNotice;
import com.seungwon.hrreward.studentattendance.domain.StudentVisit;
import com.seungwon.hrreward.studentattendance.service.AttendanceNoticeService;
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

/**
 * 보호자 앱 안 알림 (설계 6.4): 별도 테이블 없이 방문·포인트 원장·동의 기록·출석 연락(처리 시각)에서 만든다.
 * 자녀마다 연결한 시각(linked_at) 뒤의 일만 보인다. 등원·하원·포인트는 볼 수 있는 자녀(수강 중·퇴원 뒤 보관 중)만,
 * 동의 철회는 연결된 자녀 모두 — 학원 서면 철회와 다른 보호자의 앱 철회 (보는 사람 본인이 한 철회는 알리지 않는다).
 * 안 읽음 = 연결별로 마지막으로 본 시각(본 적 없으면 연결한 시각) 뒤의 일
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class GuardianFeedService {

    static final int PAGE_SIZE = 30;

    private final GuardianLinkRepository linkRepository;
    private final GuardianAuthService guardianAuth;
    private final StudentService studentService;
    private final StudentAttendanceQueryService attendanceQueryService;
    private final StudentPointService pointService;
    private final AttendanceNoticeService noticeService;
    private final Clock clock;

    /**
     * 최근 것부터 {@value #PAGE_SIZE}개. 순서는 (시각, 종류, 원본 id) 내림차순 — 방문·포인트·동의 기록은 표가 달라
     * id가 겹칠 수 있으므로 종류까지 넣은 복합 커서로 자른다(같은 시각 항목이 쪽 경계에서 빠지지 않게).
     * 종류마다 커서보다 앞의 최근 {@value #PAGE_SIZE}+1개를 읽어 합친 뒤 자른다
     * (종류별로 같은 순서로 읽으므로 합친 결과의 앞 {@value #PAGE_SIZE}개는 빠짐이 없고, 하나 더 있으면 다음 쪽이 있다)
     *
     * @param cursor 이전 응답의 nextCursor. 비우면 가장 최근부터
     */
    public GuardianFeedResponse getFeed(Long userId, String cursor) {
        FeedCursor at = cursor == null || cursor.isBlank() ? FeedCursor.LATEST : FeedCursor.parse(cursor);
        List<GuardianLink> links = guardianAuth.retainedLinks(userId); // 보관 기간이 지난 자녀는 빠진다
        int fetch = PAGE_SIZE + 1;

        // 자녀(연결)마다 연결한 시각 뒤의 일만: 유출된 코드로 연결한 사람이 지난 기록을 한꺼번에 보지 못하게 (최소 제공).
        // 출석 달력·포인트 내역·쿠폰은 자녀 화면에서 전체를 본다
        List<Entry> entries = new ArrayList<>();
        for (GuardianLink link : links) {
            Long studentId = link.getStudent().getId();
            LocalDateTime after = link.getLinkedAt();
            if (GuardianAuthService.isViewable(link.getStudent().getStatus())) {
                for (StudentVisit v : attendanceQueryService.findCheckIns(studentId, after, at.time(),
                        at.idBoundFor(Type.CHECK_IN), fetch)) {
                    entries.add(entry(Type.CHECK_IN, v.getId(), link, v.getEffectiveCheckInAt(), null, null, null, null, null));
                }
                for (StudentVisit v : attendanceQueryService.findCheckOuts(studentId, after, at.time(),
                        at.idBoundFor(Type.CHECK_OUT), fetch)) {
                    entries.add(entry(Type.CHECK_OUT, v.getId(), link, v.getEffectiveCheckOutAt(), null, null, null, null, null));
                }
                for (PointLedgerEntry e : pointService.findEntries(studentId, after, at.time(),
                        at.idBoundFor(Type.POINTS), fetch)) {
                    entries.add(entry(Type.POINTS, e.getId(), link, e.getCreatedAt(), e.getAmount(), e.getType(),
                            e.getMemo(), null, null));
                }
                for (AttendanceNotice n : noticeService.findDecided(studentId, after, at.time(),
                        at.idBoundFor(Type.ATTENDANCE_NOTICE), fetch)) {
                    entries.add(entry(Type.ATTENDANCE_NOTICE, n.getId(), link, n.getDecidedAt(), null, null, null, null,
                            new Notice(n.getType(), n.getNoticeDate(), n.getStatus())));
                }
            }
            for (StudentConsent c : studentService.findWithdrawals(studentId, userId, after, at.time(),
                    at.idBoundFor(Type.CONSENT_WITHDRAWN), fetch)) {
                entries.add(entry(Type.CONSENT_WITHDRAWN, c.getId(), link, c.getOccurredAt(), null, null, null,
                        c.getMethod(), null));
            }
        }

        entries.sort(Comparator.comparing((Entry e) -> e.item().occurredAt())
                .thenComparing(e -> e.item().type())
                .thenComparing(Entry::id).reversed());
        List<Entry> page = entries.size() > PAGE_SIZE ? entries.subList(0, PAGE_SIZE) : entries;
        String next = entries.size() > PAGE_SIZE ? FeedCursor.of(page.getLast()).format() : null;
        long unread = links.stream().mapToLong(this::unreadCount).sum();
        return new GuardianFeedResponse(page.stream().map(Entry::item).toList(), unread, next);
    }

    /** 피드를 지금까지 읽었다 (모든 자녀) */
    @Transactional
    public void markSeen(Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        linkRepository.findActiveByUser(userId).forEach(l -> l.markSeen(now));
    }

    /** 이 연결에서 안 읽은 일 수 (마지막으로 본 시각, 본 적 없으면 연결한 시각 뒤. 본인이 한 철회는 빼고) */
    public long unreadCount(GuardianLink link) {
        Long studentId = link.getStudent().getId();
        LocalDateTime after = link.seenUntil();
        long withdrawals = studentService.countWithdrawalsAfter(studentId, link.getUser().getId(), after);
        if (!GuardianAuthService.isViewable(link.getStudent().getStatus())) {
            return withdrawals;
        }
        return withdrawals + attendanceQueryService.countVisitEventsAfter(studentId, after)
                + pointService.countEntriesAfter(studentId, after) + noticeService.countDecidedAfter(studentId, after);
    }

    private static Entry entry(Type type, Long id, GuardianLink link, LocalDateTime at, Integer amount,
                               LedgerType ledgerType, String memo, ConsentMethod method, Notice notice) {
        return new Entry(new Item(type, link.getStudent().getId(), link.getStudent().getName(), at, amount,
                ledgerType, memo, method, notice, at.isAfter(link.seenUntil())), id);
    }

    // 피드 항목과 원본 행 id (커서용, 응답에는 넣지 않는다)
    private record Entry(Item item, Long id) {
    }

    /**
     * 피드 커서 (시각, 종류, 원본 id). 형식 {@code 2027-03-02T11:05:00_POINTS_42}.
     * 종류 순서는 {@link Type} 선언 순서 (같은 시각이면 뒤에 선언된 종류가 먼저 보인다)
     */
    record FeedCursor(LocalDateTime time, Type type, long id) {

        // 커서가 없으면 가장 최근부터 (DATETIME 최댓값 안쪽)
        static final FeedCursor LATEST = new FeedCursor(LocalDateTime.of(9999, 12, 31, 0, 0),
                Type.values()[Type.values().length - 1], Long.MAX_VALUE);

        static FeedCursor of(Entry e) {
            return new FeedCursor(e.item().occurredAt(), e.item().type(), e.id());
        }

        static FeedCursor parse(String value) {
            String[] parts = value.split("_", 3);
            try {
                return new FeedCursor(LocalDateTime.parse(parts[0]), Type.valueOf(parts[1]), Long.parseLong(parts[2]));
            } catch (RuntimeException e) {
                throw new BusinessException(ErrorCode.INVALID_INPUT);
            }
        }

        String format() {
            return time + "_" + type + "_" + id;
        }

        /**
         * 이 종류에서 커서 시각과 같은 시각인 행 중 어디까지 앞인가: 종류 순서가 커서보다 앞(작음)이면 모두,
         * 같으면 id가 작은 것만, 뒤(큼)면 하나도 없다
         */
        Long idBoundFor(Type source) {
            int order = source.compareTo(type);
            return order < 0 ? Long.MAX_VALUE : order == 0 ? id : Long.MIN_VALUE;
        }
    }
}
