package com.seungwon.hrreward.studentpoint.service;

import com.seungwon.hrreward.coupon.domain.Coupon;
import com.seungwon.hrreward.coupon.domain.CouponIcon;
import com.seungwon.hrreward.coupon.dto.response.CouponResponse;
import com.seungwon.hrreward.coupon.service.CouponService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.service.AcademySettingsService;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentpoint.domain.LedgerRefType;
import com.seungwon.hrreward.studentpoint.domain.PointExchangeItem;
import com.seungwon.hrreward.studentpoint.domain.PointLedgerEntry;
import com.seungwon.hrreward.studentpoint.domain.RulePeriod;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardMetric;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardRule;
import com.seungwon.hrreward.studentpoint.dto.request.PointAdjustRequest;
import com.seungwon.hrreward.studentpoint.dto.response.KioskPoints;
import com.seungwon.hrreward.studentpoint.dto.response.LedgerEntryResponse;
import com.seungwon.hrreward.studentpoint.dto.response.NextItem;
import com.seungwon.hrreward.studentpoint.dto.response.RuleProgress;
import com.seungwon.hrreward.studentpoint.dto.response.StudentBalanceResponse;
import com.seungwon.hrreward.studentpoint.dto.response.StudentPointsResponse;
import com.seungwon.hrreward.studentpoint.repository.PointExchangeItemRepository;
import com.seungwon.hrreward.studentpoint.repository.PointLedgerRepository;
import com.seungwon.hrreward.studentpoint.repository.StudentRewardRuleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 학생 포인트 (설계 academy.md 5.4·5.5): 출석 규칙 적립·취소, 개근, 수동 지급·차감, 교환과 교환 쿠폰 취소 환불.
 * 쓰기는 모두 학생 행 락 안에서 원장 행과 잔액 캐시를 함께 바꾼다. 잔액은 음수일 수 있고(적립 취소), 음수면 교환만 막는다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StudentPointService {

    static final int LEDGER_PAGE = 100;

    private final StudentRewardRuleRepository ruleRepository;
    private final PointExchangeItemRepository itemRepository;
    private final PointLedgerRepository ledgerRepository;
    private final PointAwarder awarder;
    private final List<StudentMetricSource> metricSources;
    private final StudentService studentService;
    private final AcademySettingsService settingsService;
    private final CouponService couponService;
    private final StoreService storeService;
    private final Clock clock;

    /**
     * 출석이 바뀌었다: 그 날짜가 속한 기간의 출석 횟수에 맞춰 규칙 적립을 맞춘다 (월 마감에서 판정하는 규칙은 제외).
     * 학생 행은 부르는 쪽(출석 변경)이 이미 잠갔다. 보호자 동의를 철회한 학생은 적립하지 않는다 (철회 = 즉시 사용 중지)
     *
     * @param visitId 태블릿 등원·하원이면 적립 출처, 그 밖에는 null
     */
    @Transactional
    public void reconcileAttendance(Long storeId, Long studentId, LocalDate date, Long visitId) {
        Student student = studentService.lockStudentEntity(storeId, studentId);
        if (student.isConsentWithdrawn()) {
            return;
        }
        for (StudentRewardRule rule : ruleRepository.findByStoreIdAndActiveTrueOrderById(storeId)) {
            StudentMetricSource source = source(rule.getMetric());
            if (source.judgedOnClosing()) {
                continue;
            }
            int count = count(storeId, student, rule, date);
            awarder.reconcile(student, rule, rule.getPeriod().keyOf(date), rule.awardsFor(count),
                    LedgerRefType.VISIT, visitId);
        }
    }

    /** 학생 월 마감: 개근 규칙 적립 (학생 행은 마감이 잠갔다). 보호자 동의를 철회한 학생은 빼고 */
    @Transactional
    public void awardOnClosing(Long storeId, Long closingId, YearMonth month, List<Long> perfectStudentIds) {
        List<StudentRewardRule> rules = ruleRepository.findByStoreIdAndActiveTrueOrderById(storeId).stream()
                .filter(r -> source(r.getMetric()).judgedOnClosing())
                .toList();
        for (Long studentId : perfectStudentIds) {
            Student student = studentService.lockStudentEntity(storeId, studentId);
            if (student.isConsentWithdrawn()) {
                continue;
            }
            for (StudentRewardRule rule : rules) {
                awarder.reconcile(student, rule, month.toString(), 1, LedgerRefType.STUDENT_CLOSING, closingId);
            }
        }
    }

    /** 학생 월 마감 취소: 그 마감으로 적립한 개근을 되돌린다 */
    @Transactional
    public void reverseClosing(Long storeId, Long closingId) {
        for (PointLedgerEntry award : ledgerRepository.findAwardsByRef(storeId, LedgerRefType.STUDENT_CLOSING, closingId)) {
            Student student = studentService.lockStudentEntity(storeId, award.getStudent().getId());
            awarder.reverse(student, award, award.getMemo() + " 취소 (월 마감 취소)", null);
        }
    }

    @Transactional
    public StudentPointsResponse adjust(Long storeId, Long studentId, Long userId, PointAdjustRequest request) {
        storeService.requireAcademy(storeId);
        Student student = studentService.lockStudentEntity(storeId, studentId);
        student.requireActive();
        awarder.add(student, PointLedgerEntry.manual(student, request.amount(), request.memo(), userId));
        return toResponse(storeId, student);
    }

    /** 교환: 잔액 확인 → 차감 원장 행 + 학생 쿠폰 발급을 한 트랜잭션으로 */
    @Transactional
    public CouponResponse exchange(Long storeId, Long studentId, Long userId, Long itemId) {
        storeService.requireAcademy(storeId);
        Student student = studentService.lockStudentEntity(storeId, studentId);
        student.requireActive();
        PointExchangeItem item = itemRepository.findByIdAndStoreId(itemId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.EXCHANGE_ITEM_NOT_FOUND));
        if (!item.isAvailable()) {
            throw new BusinessException(ErrorCode.EXCHANGE_ITEM_UNAVAILABLE);
        }
        PointLedgerEntry spend = PointLedgerEntry.spendExchange(student, item, userId);
        awarder.add(student, spend);
        Coupon coupon = couponService.issueForExchange(item.getTemplate(), student, userId, spend.getId());
        return couponService.getStudentCoupons(storeId, studentId).stream()
                .filter(c -> c.couponId().equals(coupon.getId())).findFirst().orElseThrow();
    }

    /** 교환 쿠폰 취소: 쿠폰을 취소하고 차감했던 포인트를 돌려준다 (사용·만료된 쿠폰은 취소 불가) */
    @Transactional
    public StudentPointsResponse cancelExchange(Long storeId, Long studentId, Long couponId, Long userId,
                                                String reason) {
        storeService.requireAcademy(storeId);
        Student student = studentService.lockStudentEntity(storeId, studentId);
        Coupon coupon = couponService.cancelStudentCoupon(storeId, studentId, couponId, userId, reason);
        PointLedgerEntry spend = ledgerRepository.findByIdAndStudentId(coupon.getLedgerId(), studentId)
                .orElseThrow(() -> new BusinessException(ErrorCode.COUPON_NOT_FOUND));
        awarder.reverse(student, spend, coupon.getName() + " 교환 취소 (환불)", userId);
        return toResponse(storeId, student);
    }

    public StudentPointsResponse getPoints(Long storeId, Long studentId) {
        storeService.requireAcademy(storeId);
        return toResponse(storeId, studentService.getStudentEntity(storeId, studentId));
    }

    /** 포인트 화면 학생 목록: 수강 중인 학생과 잔액 */
    public List<StudentBalanceResponse> getBalances(Long storeId) {
        storeService.requireAcademy(storeId);
        return studentService.getActiveStudentEntities(storeId).stream()
                .map(s -> new StudentBalanceResponse(s.getId(), s.getName(), s.getGrade(), s.getPointBalance()))
                .toList();
    }

    /**
     * 태블릿 결과 화면의 포인트. 학원 설정에서 끄면 null.
     *
     * @param balanceBefore 등원·하원 확정 전 잔액 (이번에 받은 포인트 = 지금 잔액 − 그때 잔액, 양수일 때만)
     */
    public KioskPoints kioskPoints(Long storeId, Long studentId, int balanceBefore) {
        if (!settingsService.getOrDefault(storeId).isKioskShowPoints()) {
            return null;
        }
        Student student = studentService.getStudentEntity(storeId, studentId);
        List<RuleProgress> progress = progress(storeId, student);
        KioskPoints.NextReward next = progress.stream()
                .min(Comparator.comparingInt(RuleProgress::remaining))
                .map(p -> new KioskPoints.NextReward(p.name(), p.iconKey(), p.remaining(), p.points()))
                .orElse(null);
        return new KioskPoints(Math.max(0, student.getPointBalance() - balanceBefore), student.getPointBalance(), next,
                nextItem(storeId, student.getPointBalance(), progress));
    }

    /** 보호자 피드: 자녀의 포인트 내역 (after 뒤, 최근 것부터, (시각, id)가 (before, beforeId)보다 앞). 보호자 확인은 부르는 쪽이 한다 */
    public List<PointLedgerEntry> findEntries(Long studentId, LocalDateTime after, LocalDateTime before, Long beforeId,
                                              int limit) {
        return ledgerRepository.findByStudentBetween(studentId, after, before, beforeId, PageRequest.of(0, limit));
    }

    public long countEntriesAfter(Long studentId, LocalDateTime after) {
        return ledgerRepository.countByStudentIdAndCreatedAtAfter(studentId, after);
    }

    public int balanceOf(Long storeId, Long studentId) {
        return studentService.getStudentEntity(storeId, studentId).getPointBalance();
    }

    private StudentPointsResponse toResponse(Long storeId, Student student) {
        Set<Long> reversed = new HashSet<>(ledgerRepository.findReversedIds(student.getId()));
        Map<Long, String> cancelReasons = couponService.getExchangeCancelReasons(storeId, student.getId());
        List<LedgerEntryResponse> ledger = ledgerRepository.findRecent(student.getId(), PageRequest.of(0, LEDGER_PAGE))
                .stream().map(e -> LedgerEntryResponse.of(e, reversed, cancelReasons)).toList();
        List<RuleProgress> progress = progress(storeId, student);
        return new StudentPointsResponse(student.getId(), student.getName(), student.getPointBalance(),
                progress, nextItem(storeId, student.getPointBalance(), progress), ledger,
                couponService.getStudentCoupons(storeId, student.getId()));
    }

    // 다음 목표 안내 (교환 상품 기준, 키오스크·보호자·학생 상세가 모두 여기서). 지금 바꿀 수 있는 상품만 본다. 상품이 없으면 null.
    // 이번 달 남은 날 = 오늘 뒤 남은 날 (오늘 출석은 이미 지금 횟수에 들어 있다고 본다)
    private NextItem nextItem(Long storeId, int balance, List<RuleProgress> progress) {
        List<NextItem.Candidate> items = itemRepository.findByStore(storeId).stream()
                .filter(PointExchangeItem::isAvailable)
                .map(i -> new NextItem.Candidate(i.getId(), i.getTemplate().getName(),
                        CouponIcon.keyOf(i.getTemplate().getIcon()), i.getPrice()))
                .toList();
        LocalDate today = LocalDate.now(clock);
        int monthDaysLeft = today.lengthOfMonth() - today.getDayOfMonth();
        return NextItem.pick(balance, items, progress, monthDaysLeft).orElse(null);
    }

    // 등원 때 세는 규칙들의 이번 기간 진행 (개근은 월 마감에서만 판정해 빠진다)
    private List<RuleProgress> progress(Long storeId, Student student) {
        LocalDate today = LocalDate.now(clock);
        return ruleRepository.findByStoreIdAndActiveTrueOrderById(storeId).stream()
                .filter(r -> !source(r.getMetric()).judgedOnClosing())
                .map(r -> {
                    int count = count(storeId, student, r, today);
                    return new RuleProgress(r.getId(), r.getName(), CouponIcon.keyOf(r.getIcon()), r.getThreshold(), r.getPeriod(), r.getPoints(),
                            count, r.remainingAfter(count));
                })
                .toList();
    }

    // 그 날짜가 속한 기간의 횟수. 누적(ALL)은 학생 등록일부터 오늘까지
    private int count(Long storeId, Student student, StudentRewardRule rule, LocalDate date) {
        LocalDate today = LocalDate.now(clock);
        if (rule.getPeriod() == RulePeriod.MONTH) {
            YearMonth month = YearMonth.from(date);
            return source(rule.getMetric()).count(storeId, student.getId(), month.atDay(1), month.atEndOfMonth());
        }
        return source(rule.getMetric()).count(storeId, student.getId(), student.getCreatedAt().toLocalDate(), today);
    }

    private StudentMetricSource source(StudentRewardMetric metric) {
        return sources().get(metric);
    }

    private Map<StudentRewardMetric, StudentMetricSource> sources() {
        return metricSources.stream().collect(Collectors.toMap(StudentMetricSource::metric, Function.identity()));
    }

    /** 학생 파기 배치 2단계: 그 학생의 포인트 원장 전부 */
    @Transactional
    public void deleteLedgerOfStudent(Long studentId) {
        ledgerRepository.deleteAllOfStudent(studentId);
    }
}
