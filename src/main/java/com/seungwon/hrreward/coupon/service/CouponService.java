package com.seungwon.hrreward.coupon.service;

import com.seungwon.hrreward.coupon.domain.Coupon;
import com.seungwon.hrreward.coupon.domain.CouponCode;
import com.seungwon.hrreward.coupon.domain.CouponStatus;
import com.seungwon.hrreward.coupon.domain.CouponTemplate;
import com.seungwon.hrreward.coupon.domain.CouponView;
import com.seungwon.hrreward.coupon.dto.request.CouponIssueRequest;
import com.seungwon.hrreward.coupon.dto.response.CouponPageResponse;
import com.seungwon.hrreward.coupon.dto.response.CouponResponse;
import com.seungwon.hrreward.coupon.repository.CouponRepository;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.store.domain.StoreMemberLeftEvent;
import com.seungwon.hrreward.store.domain.StoreMemberStatus;
import com.seungwon.hrreward.store.domain.StoreRole;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 매장 쿠폰 지급·사용 처리·취소와 쿠폰함. 쿠폰은 매장 혜택(음료, 식사 등)만 다룬다 — 현금성 보상은 급여로 지급한다.
 * 만료는 조회 시점 기준으로 판정한다 (배치 없음).
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CouponService {

    static final String MEMBER_LEFT_REASON = "퇴사";
    static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_CODE_ATTEMPTS = 5;

    private final CouponRepository couponRepository;
    private final CouponTemplateService templateService;
    private final StoreMemberService storeMemberService;
    private final UserService userService;
    private final Clock clock;

    /**
     * 수동 지급(칭찬). 받는 직원 행을 id 순으로 잠가 퇴사 처리(자동 취소)와 직렬화한다 — LEFT 직원에게 새 쿠폰이 붙지 않는다.
     * 받을 수 있는 사람: 이 매장의 ACTIVE 직원·매니저 중 본인 제외 (사장님 제외)
     */
    @Transactional
    public List<CouponResponse> issue(Long storeId, Long userId, CouponIssueRequest request) {
        CouponTemplate template = templateService.getTemplate(storeId, request.templateId());
        // 중지된 템플릿이면 직원을 잠그기 전에 거절한다
        template.requireActive();
        Set<Long> memberIds = new HashSet<>(request.memberIds());
        List<StoreMember> members = storeMemberService.lockMembers(storeId, memberIds);
        if (members.size() != memberIds.size()) {
            throw new BusinessException(ErrorCode.MEMBER_NOT_FOUND);
        }
        for (StoreMember member : members) {
            if (member.getStatus() != StoreMemberStatus.ACTIVE || member.getRole() == StoreRole.OWNER
                    || member.getUser().getId().equals(userId)) {
                throw new BusinessException(ErrorCode.COUPON_INVALID_RECIPIENT);
            }
        }

        LocalDateTime now = LocalDateTime.now(clock);
        User issuedBy = userService.getReference(userId);
        Set<String> codes = new HashSet<>();
        List<Coupon> coupons = members.stream()
                .map(m -> Coupon.issueManual(template, m, uniqueCode(codes), request.reason(), issuedBy, now))
                .toList();
        return couponRepository.saveAll(coupons).stream().map(c -> CouponResponse.of(c, now)).toList();
    }

    /** 지급 내역 (최신순). status가 null이면 전체 */
    public CouponPageResponse search(Long storeId, CouponView status, Long memberId, int page, int size) {
        if (memberId != null) {
            storeMemberService.getMember(storeId, memberId);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE));
        Page<Coupon> result = switch (status) {
            case null -> couponRepository.search(storeId, memberId, null, null, null, pageable);
            case AVAILABLE -> couponRepository.search(storeId, memberId, CouponStatus.ISSUED, now, null, pageable);
            case EXPIRED -> couponRepository.search(storeId, memberId, CouponStatus.ISSUED, null, now, pageable);
            case USED -> couponRepository.search(storeId, memberId, CouponStatus.USED, null, null, pageable);
            case CANCELLED -> couponRepository.search(storeId, memberId, CouponStatus.CANCELLED, null, null, pageable);
        };
        return new CouponPageResponse(result.getContent().stream().map(c -> CouponResponse.of(c, now)).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    /** 직원이 보여 준 코드로 사용 처리. 다른 매장의 코드면 존재 여부를 드러내지 않도록 404 */
    @Transactional
    public CouponResponse redeem(Long storeId, Long userId, String code) {
        Coupon coupon = couponRepository.findByCodeAndStoreIdForUpdate(CouponCode.normalize(code), storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.COUPON_NOT_FOUND));
        return use(coupon, userId);
    }

    /** 지급 내역에서 사용 처리. 쿠폰 행을 잠가 동시에 두 번 처리해도 한 번만 성공한다 */
    @Transactional
    public CouponResponse use(Long storeId, Long userId, Long couponId) {
        return use(lockCoupon(storeId, couponId), userId);
    }

    @Transactional
    public CouponResponse cancel(Long storeId, Long userId, Long couponId, String reason) {
        LocalDateTime now = LocalDateTime.now(clock);
        Coupon coupon = lockCoupon(storeId, couponId);
        coupon.cancel(userService.getReference(userId), reason, now);
        return CouponResponse.of(coupon, now);
    }

    /**
     * 내 쿠폰함 탭. AVAILABLE: 만료가 가까운 순, USED: 최근 지급 순,
     * EXPIRED: 만료와 지급 취소(사유 포함)를 함께 최근 지급 순
     */
    public List<CouponResponse> getMine(Long storeId, Long userId, CouponView tab) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Coupon> coupons = couponRepository.findMine(storeId, userId).stream()
                .filter(c -> matchesTab(c.view(now), tab))
                .toList();
        if (tab == CouponView.AVAILABLE) {
            coupons = coupons.stream().sorted(Comparator.comparing(Coupon::getExpiresAt).thenComparing(Coupon::getId)).toList();
        }
        return coupons.stream().map(c -> CouponResponse.of(c, now)).toList();
    }

    // 남의 쿠폰이면 404
    public CouponResponse getMine(Long storeId, Long userId, Long couponId) {
        return couponRepository.findMineById(couponId, storeId, userId)
                .map(c -> CouponResponse.of(c, LocalDateTime.now(clock)))
                .orElseThrow(() -> new BusinessException(ErrorCode.COUPON_NOT_FOUND));
    }

    /**
     * 퇴사(LEFT)하면 사용 가능한 쿠폰을 시스템 취소한다(사유 "퇴사", 취소자 없음). 퇴사 처리와 같은 트랜잭션에서 동기로 실행된다.
     * 재가입해도 복구하지 않는다. 직원 행과 쿠폰 행을 잠가 동시에 들어온 지급·사용 처리와 직렬화한다
     */
    @EventListener
    @Transactional
    public void handleMemberLeft(StoreMemberLeftEvent event) {
        LocalDateTime now = LocalDateTime.now(clock);
        storeMemberService.lockMembers(event.storeId(), List.of(event.memberId()));
        couponRepository.findAvailableOfMemberForUpdate(event.memberId(), now)
                .forEach(c -> c.cancel(null, MEMBER_LEFT_REASON, now));
    }

    private CouponResponse use(Coupon coupon, Long userId) {
        LocalDateTime now = LocalDateTime.now(clock);
        coupon.use(userService.getReference(userId), now);
        return CouponResponse.of(coupon, now);
    }

    // 다른 매장의 couponId면 존재 여부를 드러내지 않도록 404
    private Coupon lockCoupon(Long storeId, Long couponId) {
        return couponRepository.findByIdAndStoreIdForUpdate(couponId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.COUPON_NOT_FOUND));
    }

    private static boolean matchesTab(CouponView view, CouponView tab) {
        return switch (tab) {
            case AVAILABLE -> view == CouponView.AVAILABLE;
            case USED -> view == CouponView.USED;
            case EXPIRED, CANCELLED -> view == CouponView.EXPIRED || view == CouponView.CANCELLED;
        };
    }

    // DB의 UNIQUE(code)가 마지막 방어선. 같은 요청 안에서 만든 코드끼리도 겹치지 않게 한다
    private String uniqueCode(Set<String> taken) {
        for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
            String code = CouponCode.random();
            if (!taken.contains(code) && !couponRepository.existsByCode(code)) {
                taken.add(code);
                return code;
            }
        }
        throw new IllegalStateException("쿠폰 코드 생성 실패: 충돌이 반복됨");
    }
}
