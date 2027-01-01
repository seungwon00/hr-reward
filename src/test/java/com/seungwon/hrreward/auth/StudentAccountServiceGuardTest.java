package com.seungwon.hrreward.auth;

import com.seungwon.hrreward.auth.service.EmailVerificationService;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.global.mail.RecordingEmailSender;
import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import com.seungwon.hrreward.guardian.service.GuardianLinkService;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.user.domain.ChildOrigin;
import com.seungwon.hrreward.user.service.UserService;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 서비스 레벨 방어 (감사 문서 4.3·6.4): 필터를 거치지 않고 학생 계정 userId로 직접 불러도
// 매장 가입·보호자 연결·이메일 인증·비밀번호 재설정은 거부되고 아무것도 바뀌지 않는다 (코드 미사용, 실패 횟수 안 셈)
class StudentAccountServiceGuardTest extends GuardianApiTestSupport {

    private static final String IP = "203.0.113.1";

    @Autowired
    private StoreMemberService storeMemberService;

    @Autowired
    private GuardianLinkService guardianLinkService;

    @Autowired
    private UserService userService;

    @Autowired
    private EmailVerificationService emailVerificationService;

    @Autowired
    private RecordingEmailSender emailSender;

    @Autowired
    private StringRedisTemplate redisTemplate;

    private Long owner;
    private Long child;

    @BeforeEach
    void setUp() {
        emailSender.clear();
        owner = createUser();
        child = createChildUser(ChildOrigin.GUARDIAN);
    }

    @Test
    void studentAccountCannotJoinAStoreWithAValidInvitation() throws Exception {
        Long storeId = createStore(owner);
        String code = issueCode(storeId, owner);

        assertRestricted(() -> storeMemberService.join(child, code, IP));

        assertThat(jdbcTemplate.queryForObject("SELECT used_count FROM store_invitations WHERE store_id = ?",
                Integer.class, storeId)).isZero();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM store_members WHERE user_id = ?",
                Integer.class, child)).isZero();
        assertThat(redisTemplate.keys("rl:store_join_failure_*")).isEmpty();
    }

    @Test
    void studentAccountCannotLinkAsAGuardianWithAValidCode() throws Exception {
        Long storeId = createAcademy(owner);
        Long studentId = registerStudentId(storeId, owner, "김민준");
        String code = issueLinkCode(storeId, owner, studentId);

        assertRestricted(() -> guardianLinkService.link(child, code, IP));

        assertThat(jdbcTemplate.queryForObject(
                "SELECT used_at IS NULL FROM student_link_codes WHERE student_id = ?", Boolean.class, studentId))
                .isTrue();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM guardian_links WHERE user_id = ?",
                Integer.class, child)).isZero();
        assertThat(redisTemplate.keys("rl:guardian_link_failure_*")).isEmpty();
        // 같은 코드를 진짜 보호자는 그대로 쓸 수 있다
        linkWith(createUser(), code).andExpect(status().isCreated());
    }

    @Test
    void studentAccountCannotBeEmailVerifiedOrResetByEmail() {
        assertRestricted(() -> userService.verifyEmail(child));
        assertRestricted(() -> userService.resetPassword(child, "newPassword456!"));

        assertThat(jdbcTemplate.queryForObject("SELECT email_verified_at IS NULL FROM users WHERE id = ?",
                Boolean.class, child)).isTrue();
    }

    @Test
    void studentAccountGetsNoVerificationMail() {
        assertRestricted(() -> emailVerificationService.resend(child, IP));
        assertRestricted(() -> emailVerificationService.verify(child, "123456", IP));

        assertThat(emailSender.sent()).isEmpty();
    }

    @Test
    void standardAccountsPassTheGuard() {
        userService.requireStandard(owner);
        // 없는 사용자는 여기서 판단하지 않는다 (호출한 쪽 규칙대로)
        userService.requireStandard(999_999L);
    }

    private static void assertRestricted(ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.CHILD_ACCOUNT_RESTRICTED);
    }
}
