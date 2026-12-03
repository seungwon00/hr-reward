package com.seungwon.hrreward.coupon.domain;

import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.user.domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CouponTest {

    private static final LocalDateTime ISSUED_AT = LocalDateTime.of(2030, 12, 3, 15, 0);

    private User manager;
    private User employee;
    private CouponTemplate template;
    private StoreMember member;

    @BeforeEach
    void setUp() {
        Store store = Store.create("매장", null, null, null);
        manager = user(1L, "매니저");
        employee = user(2L, "직원");
        template = CouponTemplate.create(store, manager, "음료 1잔 무료", "아메리카노·라떼 중 1잔", 7);
        member = StoreMember.createOwner(store, employee, ISSUED_AT); // 테스트용 소속 (역할은 쿠폰 규칙과 무관)
    }

    private static User user(Long id, String name) {
        User user = User.create(name + "@test.com", "hash", name, "01000000000");
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private Coupon issue() {
        return Coupon.issueManual(template, member, "ABCDE23456", " 대타 고마워요 ", manager, ISSUED_AT);
    }

    @Test
    void expiresAtMidnightAfterLastValidDay() {
        Coupon coupon = issue();

        // 12/3 발급, 7일 → 12/9까지 사용 가능, 12/10 00:00(서울) 만료
        assertThat(coupon.getLastValidDate()).isEqualTo(LocalDate.of(2030, 12, 9));
        assertThat(coupon.getExpiresAt()).isEqualTo(LocalDateTime.of(2030, 12, 10, 0, 0));
        assertThat(Coupon.expiresAt(LocalDateTime.of(2030, 12, 3, 0, 0), 1)).isEqualTo(LocalDateTime.of(2030, 12, 4, 0, 0));
        assertThat(Coupon.expiresAt(LocalDateTime.of(2030, 12, 3, 23, 59, 59), 1)).isEqualTo(LocalDateTime.of(2030, 12, 4, 0, 0));
    }

    @Test
    void lastMinuteOfLastDayIsUsableAndMidnightIsExpired() {
        Coupon coupon = issue();

        assertThat(coupon.view(LocalDateTime.of(2030, 12, 9, 23, 59, 59, 999_999_000))).isEqualTo(CouponView.AVAILABLE);
        assertThat(coupon.view(LocalDateTime.of(2030, 12, 10, 0, 0))).isEqualTo(CouponView.EXPIRED);

        assertThatThrownBy(() -> coupon.use(manager, LocalDateTime.of(2030, 12, 10, 0, 0)))
                .extracting("errorCode").isEqualTo(ErrorCode.COUPON_EXPIRED);
        coupon.use(manager, LocalDateTime.of(2030, 12, 9, 23, 59));
        assertThat(coupon.view(LocalDateTime.of(2030, 12, 10, 0, 0))).isEqualTo(CouponView.USED);
    }

    @Test
    void snapshotsTemplateAndTrimsReason() {
        Coupon coupon = issue();
        template.change("식사 1회 제공", null, 30);

        assertThat(coupon.getName()).isEqualTo("음료 1잔 무료");
        assertThat(coupon.getDescription()).isEqualTo("아메리카노·라떼 중 1잔");
        assertThat(coupon.getReason()).isEqualTo("대타 고마워요");
        assertThat(coupon.getSource()).isEqualTo(CouponSource.MANUAL);
        assertThat(coupon.getStatus()).isEqualTo(CouponStatus.ISSUED);
    }

    @Test
    void reasonsAreOptional() {
        Coupon noReason = Coupon.issueManual(template, member, "ABCDE23457", "  ", manager, ISSUED_AT);
        assertThat(noReason.getReason()).isNull();
        assertThat(Coupon.issueManual(template, member, "ABCDE23458", null, manager, ISSUED_AT).getReason()).isNull();

        noReason.cancel(manager, "", ISSUED_AT.plusHours(1));
        assertThat(noReason.view(ISSUED_AT.plusHours(1))).isEqualTo(CouponView.CANCELLED);
        assertThat(noReason.getCancelReason()).isNull();
        assertThat(noReason.getCancelledBy()).isSameAs(manager);
    }

    @Test
    void inactiveTemplateCannotBeIssued() {
        template.deactivate();

        assertThatThrownBy(this::issue).extracting("errorCode").isEqualTo(ErrorCode.COUPON_TEMPLATE_INACTIVE);
    }

    @Test
    void usedOnceAndNotByRecipient() {
        Coupon coupon = issue();
        LocalDateTime now = ISSUED_AT.plusHours(1);

        assertThatThrownBy(() -> coupon.use(employee, now)).extracting("errorCode").isEqualTo(ErrorCode.COUPON_OWN_REDEMPTION);
        coupon.use(manager, now);
        assertThat(coupon.getUsedBy()).isSameAs(manager);
        assertThat(coupon.getUsedAt()).isEqualTo(now);
        assertThatThrownBy(() -> coupon.use(manager, now)).extracting("errorCode").isEqualTo(ErrorCode.COUPON_ALREADY_USED);
        assertThatThrownBy(() -> coupon.cancel(manager, "실수", now)).extracting("errorCode").isEqualTo(ErrorCode.COUPON_ALREADY_USED);
    }

    @Test
    void cancelOnlyBeforeUseAndExpiry() {
        Coupon coupon = issue();
        LocalDateTime now = ISSUED_AT.plusHours(1);

        coupon.cancel(null, " 퇴사 ", now);

        assertThat(coupon.view(now)).isEqualTo(CouponView.CANCELLED);
        assertThat(coupon.getCancelledBy()).isNull();
        assertThat(coupon.getCancelReason()).isEqualTo("퇴사");
        assertThatThrownBy(() -> coupon.use(manager, now)).extracting("errorCode").isEqualTo(ErrorCode.COUPON_CANCELLED);

        Coupon expired = issue();
        assertThatThrownBy(() -> expired.cancel(manager, "실수", LocalDateTime.of(2030, 12, 10, 0, 0)))
                .extracting("errorCode").isEqualTo(ErrorCode.COUPON_EXPIRED);
    }

    @Test
    void templateValidDaysAreLimited() {
        assertThatThrownBy(() -> template.change("음료 1잔 무료", null, 0)).extracting("errorCode").isEqualTo(ErrorCode.INVALID_INPUT);
        assertThatThrownBy(() -> template.change("음료 1잔 무료", null, 366)).extracting("errorCode").isEqualTo(ErrorCode.INVALID_INPUT);
    }

    @Test
    void codeInputIsNormalized() {
        assertThat(CouponCode.normalize(" abcde-23456 ")).isEqualTo("ABCDE23456");
        assertThat(CouponCode.random()).hasSize(CouponCode.LENGTH).matches("[" + CouponCode.ALPHABET + "]+");
    }
}
