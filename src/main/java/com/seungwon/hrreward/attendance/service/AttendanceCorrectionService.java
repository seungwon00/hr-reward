package com.seungwon.hrreward.attendance.service;

import com.seungwon.hrreward.attendance.domain.AttendanceCorrectionRequest;
import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import com.seungwon.hrreward.attendance.domain.AttendanceRecordHistory;
import com.seungwon.hrreward.attendance.domain.AttendanceRecordHistory.Times;
import com.seungwon.hrreward.attendance.domain.AttendanceSource;
import com.seungwon.hrreward.attendance.domain.CorrectionAction;
import com.seungwon.hrreward.attendance.domain.CorrectionDraft;
import com.seungwon.hrreward.attendance.domain.CorrectionPendingReason;
import com.seungwon.hrreward.attendance.domain.CorrectionPolicy;
import com.seungwon.hrreward.attendance.domain.CorrectionRequestType;
import com.seungwon.hrreward.attendance.dto.response.CorrectedRecordResponse;
import com.seungwon.hrreward.attendance.dto.response.CorrectionDecisionResponse;
import com.seungwon.hrreward.attendance.dto.response.CorrectionRequestResponse;
import com.seungwon.hrreward.attendance.dto.response.CorrectionResultResponse;
import com.seungwon.hrreward.attendance.dto.response.PendingCorrectionsResponse;
import com.seungwon.hrreward.attendance.dto.response.RecordHistoryResponse;
import com.seungwon.hrreward.attendance.dto.response.RecordRevertResponse;
import com.seungwon.hrreward.attendance.dto.response.WorkItemResponse;
import com.seungwon.hrreward.attendance.repository.AttendanceCorrectionRequestRepository;
import com.seungwon.hrreward.attendance.repository.AttendanceRecordHistoryRepository;
import com.seungwon.hrreward.attendance.repository.AttendanceRecordRepository;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.schedule.service.ClosedPeriodChecker;
import com.seungwon.hrreward.schedule.service.ScheduleService;
import com.seungwon.hrreward.store.domain.AttendanceCorrectionMode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 출퇴근 기록 수정·추가·되돌리기와 승인 요청.
 * 원본 시각은 바꾸지 않고 반영 시각만 바꾸며, 모든 행동을 이력(attendance_record_histories)에 남긴다.
 *
 * <p>누가 하느냐에 따른 처리
 * <ul>
 *   <li>OWNER: 본인·다른 직원 기록 모두 바로 반영</li>
 *   <li>MANAGER: 다른 직원 기록은 바로 반영(사장님 기록은 403), 본인 기록은 직원과 같은 규칙</li>
 *   <li>직원(과 매니저 본인 기록): 매장 모드가 승인 후 반영이거나, 사장님·매니저가 확인한 기록이면 승인 요청</li>
 * </ul>
 *
 * <p>동시성: 쓰기는 모두 매장 행 공유 락(근태 마감은 배타 락)을 먼저 잡고, 기록 주인의 직원 행을 잠근 뒤 확인·변경한다.
 * READ COMMITTED로 실행해서, 직원 행 락을 기다리는 동안 커밋된 다른 수정·출퇴근을 겹침 검사가 본다.
 * (REPEATABLE READ면 트랜잭션의 첫 일반 조회 시점 스냅샷을 계속 읽어서 락을 기다린 뒤에도 그 변경이 보이지 않는다.)
 * 같은 이유로 직원 행을 잠그기 전에는 기록·요청 엔티티를 읽지 않고 id만 읽는다.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AttendanceCorrectionService {

    // 겹침 후보를 읽는 범위: 가장 긴 근무(일정 24시간 + 퇴근 가능 6시간)보다 넉넉하게
    private static final Duration OVERLAP_LOOKBACK = Duration.ofDays(2);

    private final AttendanceRecordRepository recordRepository;
    private final AttendanceCorrectionRequestRepository requestRepository;
    private final AttendanceRecordHistoryRepository historyRepository;
    private final AttendanceService attendanceService;
    private final ScheduleService scheduleService;
    private final StoreService storeService;
    private final StoreMemberService storeMemberService;
    private final UserService userService;
    private final ClosedPeriodChecker closedPeriodChecker;
    private final Clock clock;

    /** 기록 수정. 다른 직원의 기록이면 직원에게는 404 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CorrectionResultResponse correct(Long storeId, Long userId, Long recordId, CorrectionDraft draft) {
        Store store = storeService.lockForShare(storeId);
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        Long ownerId = recordRepository.findActiveMemberId(recordId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ATTENDANCE_RECORD_NOT_FOUND));
        boolean own = ownerId.equals(actor.memberId());
        if (!own && actor.role() == StoreRole.EMPLOYEE) {
            throw new BusinessException(ErrorCode.ATTENDANCE_RECORD_NOT_FOUND);
        }
        requireNotOwnerOfManager(actor, lockMember(storeId, ownerId));
        AttendanceRecord record = findActiveRecord(storeId, recordId);
        LocalDateTime now = LocalDateTime.now(clock);

        requireNotClosed(storeId, record.attributedDate(),
                AttendanceRecord.attributedDate(record.getSchedule(), draft.clockInAt()));
        if (record.isWorking(now)) {
            throw new BusinessException(ErrorCode.CORRECTION_RECORD_IN_PROGRESS);
        }
        requireNoPendingOf(record);
        validate(record.getSchedule(), draft, now);
        requireNoOverlap(ownerId, record.getId(), null, draft.clockInAt(), draft.clockOutAt(), now);

        AttendanceRecordHistory.Actor historyActor = historyActor(store, userId, actor);
        Times before = Times.effectiveOf(record);
        CorrectionPendingReason pendingReason = pendingReason(store, actor, own, record.isManagerReviewed());
        if (pendingReason != null) {
            AttendanceCorrectionRequest request = saveRequest(
                    AttendanceCorrectionRequest.edit(record, draft, pendingReason, historyActor.user(), now));
            historyRepository.save(AttendanceRecordHistory.ofRequest(request, CorrectionAction.REQUESTED,
                    historyActor, before, new Times(draft.clockInAt(), draft.clockOutAt()), now));
            return CorrectionResultResponse.pending(attendanceService.toItem(record.getSchedule(), record),
                    CorrectionRequestResponse.from(request));
        }

        record.correct(draft.clockInAt(), draft.clockOutAt(), now);
        if (!own) {
            record.markManagerReviewed(now);
        }
        historyRepository.save(AttendanceRecordHistory.ofRecord(record, CorrectionAction.EDITED, historyActor,
                before, draft, now));
        return CorrectionResultResponse.applied(attendanceService.toItem(record.getSchedule(), record));
    }

    /**
     * 기록 추가 (출근 버튼을 깜빡한 지난 근무). memberId가 null이면 본인.
     * 직원이 다른 직원의 기록을 추가하려 하면 403. scheduleId를 주면 그 직원의 일정에 연결한다
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CorrectionResultResponse add(Long storeId, Long userId, Long memberId, Long scheduleId,
                                        CorrectionDraft draft) {
        Store store = storeService.lockForShare(storeId);
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        Long targetId = memberId != null ? memberId : actor.memberId();
        boolean own = targetId.equals(actor.memberId());
        if (!own && actor.role() == StoreRole.EMPLOYEE) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        StoreMember member = lockMember(storeId, targetId);
        requireNotOwnerOfManager(actor, member);
        // 퇴사한 직원의 지난 근무는 관리자가 추가할 수 있다. 가입 신청 중·거절된 직원은 근무가 없다
        if (member.getStatus() != StoreMemberStatus.ACTIVE && member.getStatus() != StoreMemberStatus.LEFT) {
            throw new BusinessException(ErrorCode.INVALID_MEMBER_STATUS);
        }
        WorkSchedule schedule = scheduleId == null ? null : findScheduleOf(storeId, scheduleId, member);
        LocalDateTime now = LocalDateTime.now(clock);

        requireNotClosed(storeId, AttendanceRecord.attributedDate(schedule, draft.clockInAt()));
        if (schedule != null) {
            requireScheduleFree(schedule);
        }
        validate(schedule, draft, now);
        requireNoOverlap(member.getId(), null, null, draft.clockInAt(), draft.clockOutAt(), now);

        AttendanceRecordHistory.Actor historyActor = historyActor(store, userId, actor);
        CorrectionPendingReason pendingReason = pendingReason(store, actor, own, false);
        if (pendingReason != null) {
            AttendanceCorrectionRequest request = saveRequest(
                    AttendanceCorrectionRequest.add(member, schedule, draft, pendingReason, historyActor.user(), now));
            historyRepository.save(AttendanceRecordHistory.ofRequest(request, CorrectionAction.REQUESTED,
                    historyActor, Times.NONE, new Times(draft.clockInAt(), draft.clockOutAt()), now));
            return CorrectionResultResponse.pending(schedule != null ? attendanceService.toItem(schedule, null) : null,
                    CorrectionRequestResponse.from(request));
        }

        AttendanceRecord record = saveRecord(AttendanceRecord.add(member, schedule, draft.clockInAt(),
                draft.clockOutAt()));
        if (!own) {
            record.markManagerReviewed(now);
        }
        historyRepository.save(AttendanceRecordHistory.ofRecord(record, CorrectionAction.ADDED, historyActor,
                Times.NONE, draft, now));
        return CorrectionResultResponse.applied(attendanceService.toItem(schedule, record));
    }

    /**
     * 되돌리기 (OWNER·MANAGER). 버튼으로 찍은 기록은 원본 시각으로, 나중에 추가한 기록은 무효 처리한다.
     * 대기 요청이 걸린 기록은 요청을 먼저 처리해야 한다
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public RecordRevertResponse revert(Long storeId, Long userId, Long recordId) {
        Store store = storeService.lockForShare(storeId);
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        Long ownerId = recordRepository.findActiveMemberId(recordId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.ATTENDANCE_RECORD_NOT_FOUND));
        boolean own = ownerId.equals(actor.memberId());
        requireNotOwnerOfManager(actor, lockMember(storeId, ownerId));
        AttendanceRecord record = findActiveRecord(storeId, recordId);
        LocalDateTime now = LocalDateTime.now(clock);

        boolean punched = record.getSource() == AttendanceSource.PUNCH;
        // 일정 외 근무를 다른 날로 옮겼다면 되돌릴 때 원래 날로 돌아간다 → 두 날 모두 마감 전이어야 한다
        requireNotClosed(storeId, record.attributedDate(), punched
                ? AttendanceRecord.attributedDate(record.getSchedule(), record.getClockInAt())
                : record.attributedDate());
        requireNoPendingOf(record);
        if (punched) {
            if (!record.isCorrected()) {
                throw new BusinessException(ErrorCode.ATTENDANCE_RECORD_NOT_CORRECTED);
            }
            requireNoOverlap(ownerId, record.getId(), null, record.getClockInAt(), record.getClockOutAt(), now);
        }

        AttendanceRecordHistory.Actor historyActor = historyActor(store, userId, actor);
        Times before = Times.effectiveOf(record);
        record.revert(historyActor.user(), now);
        if (!own) {
            record.markManagerReviewed(now);
        }
        historyRepository.save(AttendanceRecordHistory.ofRecord(record,
                record.isVoided() ? CorrectionAction.VOIDED : CorrectionAction.REVERTED, historyActor, before, null,
                now));
        WorkItemResponse item;
        if (!record.isVoided()) {
            item = attendanceService.toItem(record.getSchedule(), record);
        } else {
            item = record.getSchedule() != null ? attendanceService.toItem(record.getSchedule(), null) : null;
        }
        return new RecordRevertResponse(record.getId(), record.isVoided(), item);
    }

    /**
     * 승인 (OWNER·MANAGER). 매니저는 본인 요청을 승인할 수 없다.
     * 요청 뒤 상황이 바뀌었을 수 있어서 마감·시각·겹침을 지금 기준으로 다시 확인하고, 안 되면 요청은 대기로 남는다
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CorrectionDecisionResponse approve(Long storeId, Long userId, Long requestId) {
        Store store = storeService.lockForShare(storeId);
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        Long ownerId = requestRepository.findMemberId(requestId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CORRECTION_REQUEST_NOT_FOUND));
        if (ownerId.equals(actor.memberId()) && actor.role() != StoreRole.OWNER) {
            throw new BusinessException(ErrorCode.CORRECTION_SELF_APPROVAL_FORBIDDEN);
        }
        lockMember(storeId, ownerId);
        AttendanceCorrectionRequest request = findPendingRequest(storeId, requestId);
        LocalDateTime now = LocalDateTime.now(clock);
        CorrectionDraft draft = request.toDraft();

        requireNotClosed(storeId, request.getOriginalAttributedDate(), request.getAttributedDate());
        AttendanceRecordHistory.Actor historyActor = historyActor(store, userId, actor);
        AttendanceRecord record;
        Times before;
        if (request.getType() == CorrectionRequestType.EDIT) {
            record = request.getRecord();
            if (record.isVoided()) {
                throw new BusinessException(ErrorCode.ATTENDANCE_RECORD_NOT_FOUND);
            }
            validate(record.getSchedule(), draft, now);
            requireNoOverlap(ownerId, record.getId(), request.getId(), draft.clockInAt(), draft.clockOutAt(), now);
            before = Times.effectiveOf(record);
            record.correct(draft.clockInAt(), draft.clockOutAt(), now);
        } else {
            WorkSchedule schedule = request.getSchedule();
            if (schedule != null && recordRepository.existsActiveByScheduleId(schedule.getId())) {
                throw new BusinessException(ErrorCode.SCHEDULE_ALREADY_HAS_ATTENDANCE);
            }
            validate(schedule, draft, now);
            requireNoOverlap(ownerId, null, request.getId(), draft.clockInAt(), draft.clockOutAt(), now);
            before = Times.NONE;
            // 허용 시간은 기록이 생기는 승인 시점의 매장 설정으로 스냅샷한다
            record = saveRecord(AttendanceRecord.add(request.getMember(), schedule, draft.clockInAt(),
                    draft.clockOutAt()));
        }
        request.approve(historyActor.user(), record, now);
        historyRepository.save(AttendanceRecordHistory.ofRequest(request, CorrectionAction.APPROVED, historyActor,
                before, Times.effectiveOf(record), now));
        return new CorrectionDecisionResponse(CorrectionRequestResponse.from(request),
                attendanceService.toItem(record.getSchedule(), record));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CorrectionDecisionResponse reject(Long storeId, Long userId, Long requestId, String note) {
        Store store = storeService.lockForShare(storeId);
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        Long ownerId = requestRepository.findMemberId(requestId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CORRECTION_REQUEST_NOT_FOUND));
        lockMember(storeId, ownerId);
        AttendanceCorrectionRequest request = findPendingRequest(storeId, requestId);
        LocalDateTime now = LocalDateTime.now(clock);

        AttendanceRecordHistory.Actor historyActor = historyActor(store, userId, actor);
        request.reject(historyActor.user(), note == null || note.isBlank() ? null : note.strip(), now);
        historyRepository.save(AttendanceRecordHistory.ofRequest(request, CorrectionAction.REJECTED, historyActor,
                currentTimes(request), requestedTimes(request), now));
        return new CorrectionDecisionResponse(CorrectionRequestResponse.from(request), null);
    }

    // 요청한 본인만 취소할 수 있다. 다른 사람의 요청이면 404
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CorrectionDecisionResponse cancel(Long storeId, Long userId, Long requestId) {
        Store store = storeService.lockForShare(storeId);
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        Long ownerId = requestRepository.findMemberId(requestId, storeId)
                .filter(id -> id.equals(actor.memberId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.CORRECTION_REQUEST_NOT_FOUND));
        lockMember(storeId, ownerId);
        AttendanceCorrectionRequest request = findPendingRequest(storeId, requestId);
        LocalDateTime now = LocalDateTime.now(clock);

        AttendanceRecordHistory.Actor historyActor = historyActor(store, userId, actor);
        request.cancel(historyActor.user(), now);
        historyRepository.save(AttendanceRecordHistory.ofRequest(request, CorrectionAction.CANCELLED, historyActor,
                currentTimes(request), requestedTimes(request), now));
        return new CorrectionDecisionResponse(CorrectionRequestResponse.from(request), null);
    }

    // 원본·반영 시각과 이력. 직원은 본인 기록만 (아니면 404). 무효 처리된 기록도 볼 수 있다
    public RecordHistoryResponse getHistory(Long storeId, Long userId, Long recordId) {
        StoreMemberService.Actor actor = storeMemberService.getActor(storeId, userId);
        AttendanceRecord record = recordRepository.findWithMember(recordId, storeId)
                .filter(r -> actor.role() != StoreRole.EMPLOYEE || r.getMember().getId().equals(actor.memberId()))
                .orElseThrow(() -> new BusinessException(ErrorCode.ATTENDANCE_RECORD_NOT_FOUND));
        return RecordHistoryResponse.of(record, historyRepository.findOfRecord(recordId));
    }

    // 관리자 승인 목록: 매장의 대기 요청 전체 (매장 모드와 관계없이)
    public PendingCorrectionsResponse getPending(Long storeId) {
        return PendingCorrectionsResponse.of(requestRepository.findPendingByStore(storeId).stream()
                .map(CorrectionRequestResponse::from)
                .toList());
    }

    // 내 요청: 원래 귀속일이나 새 귀속일이 [from, to]인 것
    public List<CorrectionRequestResponse> getMine(Long storeId, Long userId, LocalDate from, LocalDate to) {
        long days = ChronoUnit.DAYS.between(from, to) + 1;
        if (days < 1 || days > AttendanceService.MAX_PERIOD_DAYS) {
            throw new BusinessException(ErrorCode.INVALID_INPUT,
                    "조회 기간은 1~" + AttendanceService.MAX_PERIOD_DAYS + "일이어야 합니다.");
        }
        return requestRepository.findOfUser(storeId, userId, from, to).stream()
                .map(CorrectionRequestResponse::from)
                .toList();
    }

    /** 마감 차단: 원래 귀속일이나 새 귀속일이 그 달인 대기 요청 수 */
    public long countPending(Long storeId, YearMonth month) {
        return requestRepository.countPendingInPeriod(storeId, month.atDay(1), month.atEndOfMonth());
    }

    /**
     * 마감 화면 "수정한 기록": 근무 항목 중 수정된 기록과 마지막 반영 이력(사유·한 사람).
     * 이력은 기록 수와 관계없이 한 번에 읽는다
     */
    public List<CorrectedRecordResponse> getCorrected(List<WorkItemResponse> items) {
        List<WorkItemResponse> corrected = items.stream().filter(WorkItemResponse::corrected).toList();
        if (corrected.isEmpty()) {
            return List.of();
        }
        Map<Long, AttendanceRecordHistory> latest = historyRepository.findLatestAppliedOfRecords(
                        corrected.stream().map(WorkItemResponse::attendanceId).toList()).stream()
                .collect(Collectors.toMap(h -> h.getRecord().getId(), Function.identity()));
        return corrected.stream()
                .map(i -> CorrectedRecordResponse.of(i,
                        (i.scheduledStartAt() != null ? i.scheduledStartAt() : i.clockInAt()).toLocalDate(),
                        latest.get(i.attendanceId())))
                .toList();
    }

    /**
     * 바로 반영이면 null, 승인이 필요하면 그 이유.
     * OWNER는 늘 바로, MANAGER는 다른 직원 기록이면 바로. 본인 기록(직원·매니저)은
     * 사장님·매니저가 확인한 기록이면 매장 모드와 관계없이 승인, 아니면 매장 모드를 따른다
     */
    static CorrectionPendingReason pendingReason(Store store, StoreMemberService.Actor actor, boolean own,
                                                 boolean managerReviewed) {
        if (actor.role() == StoreRole.OWNER || !own) {
            return null;
        }
        if (managerReviewed) {
            return CorrectionPendingReason.MANAGER_REVIEWED;
        }
        return store.getAttendanceCorrectionMode() == AttendanceCorrectionMode.APPROVAL
                ? CorrectionPendingReason.APPROVAL_MODE
                : null;
    }

    // 매니저는 사장님 기록을 고치거나 되돌리거나 대신 추가할 수 없다 (매니저끼리는 된다)
    private static void requireNotOwnerOfManager(StoreMemberService.Actor actor, StoreMember target) {
        if (actor.role() == StoreRole.MANAGER && target.getRole() == StoreRole.OWNER) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
    }

    private StoreMember lockMember(Long storeId, Long memberId) {
        return storeMemberService.lockMembers(storeId, List.of(memberId)).stream()
                .findFirst()
                .orElseThrow(() -> new BusinessException(ErrorCode.MEMBER_NOT_FOUND));
    }

    private AttendanceRecord findActiveRecord(Long storeId, Long recordId) {
        return recordRepository.findWithMember(recordId, storeId)
                .filter(r -> !r.isVoided())
                .orElseThrow(() -> new BusinessException(ErrorCode.ATTENDANCE_RECORD_NOT_FOUND));
    }

    private AttendanceCorrectionRequest findPendingRequest(Long storeId, Long requestId) {
        AttendanceCorrectionRequest request = requestRepository.findWithMember(requestId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.CORRECTION_REQUEST_NOT_FOUND));
        if (!request.isPending()) {
            throw new BusinessException(ErrorCode.CORRECTION_REQUEST_DECIDED);
        }
        return request;
    }

    // 다른 매장의 일정이거나 다른 직원의 일정이면 404
    private WorkSchedule findScheduleOf(Long storeId, Long scheduleId, StoreMember member) {
        WorkSchedule schedule = scheduleService.getSchedule(storeId, scheduleId);
        if (!schedule.getMember().getId().equals(member.getId())) {
            throw new BusinessException(ErrorCode.SCHEDULE_NOT_FOUND);
        }
        return schedule;
    }

    private void requireScheduleFree(WorkSchedule schedule) {
        if (recordRepository.existsActiveByScheduleId(schedule.getId())) {
            throw new BusinessException(ErrorCode.SCHEDULE_ALREADY_HAS_ATTENDANCE);
        }
        if (requestRepository.existsPendingAddByScheduleId(schedule.getId())) {
            throw new BusinessException(ErrorCode.CORRECTION_PENDING_EXISTS);
        }
    }

    private void requireNoPendingOf(AttendanceRecord record) {
        if (requestRepository.existsPendingByRecordId(record.getId())) {
            throw new BusinessException(ErrorCode.CORRECTION_PENDING_EXISTS);
        }
    }

    private void requireNotClosed(Long storeId, LocalDate... days) {
        for (LocalDate day : days) {
            if (closedPeriodChecker.isClosed(storeId, day, day)) {
                throw new BusinessException(ErrorCode.ATTENDANCE_PERIOD_CLOSED);
            }
        }
    }

    private static void validate(WorkSchedule schedule, CorrectionDraft draft, LocalDateTime now) {
        CorrectionPolicy.validate(schedule != null ? schedule.getStartAt() : null,
                schedule != null ? schedule.getEndAt() : null, draft.clockInAt(), draft.clockOutAt(), now);
    }

    /**
     * 같은 직원의 다른 유효한 기록·대기 요청과 [clockInAt, clockOutAt)이 겹치면 409. 맞닿는 것은 겹침이 아니다.
     * 퇴근 시각이 없는 기록은 근무 중이면 끝이 열린 구간, 미퇴근이면 출근 시각 한 점으로 본다.
     * clockOutAt이 null이면(원본이 미퇴근인 기록을 되돌릴 때) 출근 시각 한 점으로 검사한다
     */
    private void requireNoOverlap(Long memberId, Long excludeRecordId, Long excludeRequestId,
                                  LocalDateTime clockInAt, LocalDateTime clockOutAt, LocalDateTime now) {
        LocalDateTime end = clockOutAt != null ? clockOutAt : pointEnd(clockInAt);
        boolean overlapsRecord = recordRepository.findOverlapCandidates(memberId, excludeRecordId,
                        clockInAt.minus(OVERLAP_LOOKBACK), end).stream()
                .anyMatch(other -> other.getEffectiveClockInAt().isBefore(end) && endOf(other, now).isAfter(clockInAt));
        if (overlapsRecord || requestRepository.existsPendingOverlap(memberId, excludeRequestId, clockInAt, end)) {
            throw new BusinessException(ErrorCode.CORRECTION_OVERLAP);
        }
    }

    private static LocalDateTime endOf(AttendanceRecord record, LocalDateTime now) {
        if (record.getEffectiveClockOutAt() != null) {
            return record.getEffectiveClockOutAt();
        }
        return record.isWorking(now) ? LocalDateTime.MAX : pointEnd(record.getEffectiveClockInAt());
    }

    // 한 점을 DB 정밀도(마이크로초) 1칸짜리 구간으로
    private static LocalDateTime pointEnd(LocalDateTime time) {
        return time.plus(1, ChronoUnit.MICROS);
    }

    private AttendanceCorrectionRequest saveRequest(AttendanceCorrectionRequest request) {
        try {
            return requestRepository.saveAndFlush(request);
        } catch (DataIntegrityViolationException e) {
            // 직원 행 락으로 막히지만, 기록·일정당 대기 요청 1개 유니크 제약이 마지막 방어선
            throw new BusinessException(ErrorCode.CORRECTION_PENDING_EXISTS);
        }
    }

    private AttendanceRecord saveRecord(AttendanceRecord record) {
        try {
            return recordRepository.saveAndFlush(record);
        } catch (DataIntegrityViolationException e) {
            // 직원 행 락으로 막히지만, 일정당 유효한 기록 1개 유니크 제약이 마지막 방어선
            throw new BusinessException(ErrorCode.SCHEDULE_ALREADY_HAS_ATTENDANCE);
        }
    }

    private AttendanceRecordHistory.Actor historyActor(Store store, Long userId, StoreMemberService.Actor actor) {
        return new AttendanceRecordHistory.Actor(userService.getReference(userId), actor.role(),
                store.getAttendanceCorrectionMode());
    }

    private static Times currentTimes(AttendanceCorrectionRequest request) {
        return request.getRecord() != null ? Times.effectiveOf(request.getRecord()) : Times.NONE;
    }

    private static Times requestedTimes(AttendanceCorrectionRequest request) {
        return new Times(request.getRequestedClockInAt(), request.getRequestedClockOutAt());
    }
}
