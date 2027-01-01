package com.seungwon.hrreward.store;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.TestcontainersConfiguration;
import com.seungwon.hrreward.global.auth.JwtTokenProvider;
import com.seungwon.hrreward.user.domain.AccountType;
import com.seungwon.hrreward.user.domain.ChildOrigin;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 매장 API 통합 테스트 공통: 실제 JWT로 인증하고, 테스트마다 매장 관련 데이터를 지운다
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public abstract class StoreApiTestSupport {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @AfterEach
    void cleanUpStoreData() {
        jdbcTemplate.update("DELETE FROM child_account_guardians");
        jdbcTemplate.update("DELETE FROM student_account_link_codes");
        jdbcTemplate.update("DELETE FROM guardian_links");
        jdbcTemplate.update("DELETE FROM student_link_codes");
        jdbcTemplate.update("DELETE FROM student_closing_summaries");
        jdbcTemplate.update("DELETE FROM student_attendance_closings");
        jdbcTemplate.update("DELETE FROM coupons");
        jdbcTemplate.update("DELETE FROM student_point_ledger");
        jdbcTemplate.update("DELETE FROM point_exchange_items");
        jdbcTemplate.update("DELETE FROM student_reward_rules");
        jdbcTemplate.update("DELETE FROM attendance_notices");
        jdbcTemplate.update("DELETE FROM student_session_marks");
        jdbcTemplate.update("DELETE FROM student_visits");
        jdbcTemplate.update("DELETE FROM kiosk_devices");
        jdbcTemplate.update("DELETE FROM academy_holidays");
        jdbcTemplate.update("DELETE FROM class_enrollments");
        jdbcTemplate.update("DELETE FROM class_schedules");
        jdbcTemplate.update("DELETE FROM classes");
        jdbcTemplate.update("DELETE FROM student_consents");
        jdbcTemplate.update("DELETE FROM consent_withdrawal_records");
        jdbcTemplate.update("DELETE FROM students");
        jdbcTemplate.update("DELETE FROM student_groups");
        jdbcTemplate.update("DELETE FROM academy_settings");
        jdbcTemplate.update("DELETE FROM payroll_statement_lines");
        jdbcTemplate.update("DELETE FROM payroll_statements");
        jdbcTemplate.update("DELETE FROM hourly_wages");
        jdbcTemplate.update("DELETE FROM store_member_pay_profiles");
        jdbcTemplate.update("DELETE FROM store_pay_settings");
        jdbcTemplate.update("DELETE FROM coupons");
        jdbcTemplate.update("DELETE FROM reward_candidates");
        jdbcTemplate.update("DELETE FROM reward_rules");
        jdbcTemplate.update("DELETE FROM coupon_templates");
        jdbcTemplate.update("DELETE FROM attendance_closing_summaries");
        jdbcTemplate.update("DELETE FROM attendance_closings");
        jdbcTemplate.update("DELETE FROM attendance_record_histories");
        jdbcTemplate.update("DELETE FROM attendance_correction_requests");
        jdbcTemplate.update("DELETE FROM attendance_records");
        jdbcTemplate.update("DELETE FROM shift_swap_requests");
        jdbcTemplate.update("DELETE FROM work_schedules");
        jdbcTemplate.update("DELETE FROM store_invitations");
        jdbcTemplate.update("DELETE FROM store_members");
        jdbcTemplate.update("DELETE FROM stores");
        jdbcTemplate.update("DELETE FROM user_terms_agreements");
        jdbcTemplate.update("DELETE FROM users");
        // 요청 횟수 제한 카운터(초대 코드 가입 실패 등)가 다음 테스트로 넘어가지 않게
        redisTemplate.execute(connection -> {
            connection.serverCommands().flushAll();
            return null;
        }, true);
    }

    // 이메일 인증을 마친 사용자 (매장 생성에 인증이 필요하다)
    protected Long createUser() {
        User user = newUser();
        user.verifyEmail(LocalDateTime.now());
        return userRepository.save(user).getId();
    }

    protected Long createUnverifiedUser() {
        return userRepository.save(newUser()).getId();
    }

    // 학생 계정 (로그인 ID, 이메일 없음)
    protected Long createChildUser(ChildOrigin origin) {
        int n = SEQ.incrementAndGet();
        return userRepository.save(User.createChild("kid" + n, "hash", "학생" + n, origin)).getId();
    }

    private static User newUser() {
        int n = SEQ.incrementAndGet();
        return User.create("user" + n + "@test.com", "hash", "직원" + n, "01012345678");
    }

    protected ResultActions getAs(Long userId, String url) throws Exception {
        return perform(get(url), userId);
    }

    protected ResultActions postAs(Long userId, String url) throws Exception {
        return perform(post(url), userId);
    }

    protected ResultActions postAs(Long userId, String url, String json) throws Exception {
        return perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json), userId);
    }

    protected ResultActions patchAs(Long userId, String url, String json) throws Exception {
        return perform(patch(url).contentType(MediaType.APPLICATION_JSON).content(json), userId);
    }

    protected ResultActions putAs(Long userId, String url, String json) throws Exception {
        return perform(put(url).contentType(MediaType.APPLICATION_JSON).content(json), userId);
    }

    protected ResultActions deleteAs(Long userId, String url) throws Exception {
        return perform(delete(url), userId);
    }

    // 다른 IP에서 보낸 요청 (IP별 요청 횟수 제한 확인용)
    protected ResultActions postAsFrom(String ip, Long userId, String url, String json) throws Exception {
        return perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json).with(request -> {
            request.setRemoteAddr(ip);
            return request;
        }), userId);
    }

    // 로그인·재발급처럼 DB의 이메일 인증 여부·계정 종류를 토큰에 담는다 (인증 전이면 대부분의 API가 403 A008).
    // JPA가 아닌 JdbcTemplate으로 읽어 쿼리 수를 세는 테스트(Hibernate Statistics)에 잡히지 않게 한다
    protected ResultActions perform(MockHttpServletRequestBuilder builder, Long userId) throws Exception {
        var row = jdbcTemplate.queryForMap(
                "SELECT email_verified_at IS NOT NULL AS ev, account_type AS at FROM users WHERE id = ?", userId);
        boolean emailVerified = ((Number) row.get("ev")).intValue() == 1;
        AccountType accountType = AccountType.valueOf((String) row.get("at"));
        return mockMvc.perform(builder.header(HttpHeaders.AUTHORIZATION,
                "Bearer " + jwtTokenProvider.createAccessToken(userId, 0L, emailVerified, accountType)));
    }

    protected Long createStore(Long ownerId) throws Exception {
        String body = postAs(ownerId, "/api/v1/stores", "{\"name\":\"매장" + SEQ.incrementAndGet() + "\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.storeId")).longValue();
    }

    protected String issueCode(Long storeId, Long managerId, String json) throws Exception {
        String body = postAs(managerId, "/api/v1/stores/" + storeId + "/invitation", json)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.code");
    }

    protected String issueCode(Long storeId, Long managerId) throws Exception {
        return issueCode(storeId, managerId, "{}");
    }

    protected Long join(Long userId, String code) throws Exception {
        String body = postAs(userId, "/api/v1/stores/join", "{\"code\":\"" + code + "\"}")
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.memberId")).longValue();
    }

    // 초대 코드 발급 → 가입 신청 → 승인까지 마친 ACTIVE 직원
    protected Long addActiveEmployee(Long storeId, Long ownerId, Long userId) throws Exception {
        Long memberId = join(userId, issueCode(storeId, ownerId));
        postAs(ownerId, membersUrl(storeId) + "/" + memberId + "/approve").andExpect(status().isOk());
        return memberId;
    }

    protected Long addActiveManager(Long storeId, Long ownerId, Long userId) throws Exception {
        Long memberId = addActiveEmployee(storeId, ownerId, userId);
        patchAs(ownerId, membersUrl(storeId) + "/" + memberId + "/role", "{\"role\":\"MANAGER\"}")
                .andExpect(status().isOk());
        return memberId;
    }

    protected Long createSchedule(Long managerId, Long storeId, Long memberId, String startAt, String endAt)
            throws Exception {
        return createSchedule(managerId, storeId, memberId, startAt, endAt, 0);
    }

    protected Long createSchedule(Long managerId, Long storeId, Long memberId, String startAt, String endAt,
                                  int breakMinutes) throws Exception {
        String body = postAs(managerId, schedulesUrl(storeId), scheduleJson(memberId, startAt, endAt, breakMinutes))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.scheduleId")).longValue();
    }

    protected static String scheduleJson(Long memberId, String startAt, String endAt) {
        return scheduleJson(memberId, startAt, endAt, 0);
    }

    protected static String scheduleJson(Long memberId, String startAt, String endAt, int breakMinutes) {
        return "{\"memberId\":" + memberId + ",\"startAt\":\"" + startAt + "\",\"endAt\":\"" + endAt
                + "\",\"breakMinutes\":" + breakMinutes + "}";
    }

    protected static String scheduleUpdateJson(String startAt, String endAt, int breakMinutes) {
        return "{\"startAt\":\"" + startAt + "\",\"endAt\":\"" + endAt + "\",\"breakMinutes\":" + breakMinutes + "}";
    }

    protected Long memberIdOf(Long storeId, Long userId) {
        return jdbcTemplate.queryForObject(
                "SELECT id FROM store_members WHERE store_id = ? AND user_id = ?", Long.class, storeId, userId);
    }

    protected static String schedulesUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/schedules";
    }

    protected static String membersUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/members";
    }

    protected static String invitationUrl(Long storeId) {
        return "/api/v1/stores/" + storeId + "/invitation";
    }
}
