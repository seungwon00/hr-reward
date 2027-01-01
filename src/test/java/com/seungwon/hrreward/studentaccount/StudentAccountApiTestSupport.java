package com.seungwon.hrreward.studentaccount;

import com.jayway.jsonpath.JsonPath;
import com.seungwon.hrreward.auth.AuthRequests;
import com.seungwon.hrreward.guardian.GuardianApiTestSupport;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// 학생 계정 API 통합 테스트 공통: 보호자 생성, 학생 연결 코드 발급, 본인 가입, 학생 계정 로그인
public abstract class StudentAccountApiTestSupport extends GuardianApiTestSupport {

    protected static final String PASSWORD = "password123!";
    protected static final String GUARDIAN_VERSION = "SA-G-1";
    protected static final String SELF_VERSION = "SA-S-1";
    protected static final String IP = "203.0.113.7";

    @Autowired
    protected StringRedisTemplate redisTemplate;

    protected static String accountUrl(Long studentId) {
        return childUrl(studentId) + "/account";
    }

    protected static String academyUrl(Long storeId, Long studentId) {
        return studentsUrl(storeId) + "/" + studentId;
    }

    protected ResultActions guardianCreate(Long guardian, Long studentId, String loginId) throws Exception {
        return postAs(guardian, accountUrl(studentId), """
                {"loginId":"%s","password":"%s","consentVersion":"%s"}""".formatted(loginId, PASSWORD, GUARDIAN_VERSION));
    }

    protected ResultActions issueAccountCodeAs(Long managerId, Long storeId, Long studentId) throws Exception {
        return postAs(managerId, academyUrl(storeId, studentId) + "/account-codes", "{\"ageConfirmed\":true}");
    }

    /** 원장·실장이 발급한 학생 연결 코드 원문 */
    protected String issueAccountCode(Long storeId, Long managerId, Long studentId) throws Exception {
        String body = issueAccountCodeAs(managerId, storeId, studentId).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.code");
    }

    protected ResultActions signUp(String code, String loginId) throws Exception {
        return signUpFrom(IP, code, loginId);
    }

    protected ResultActions signUpFrom(String ip, String code, String loginId) throws Exception {
        return signUpJson(ip, """
                {"code":"%s","loginId":"%s","password":"%s","selfAgeConfirmed":true,"consentVersion":"%s"}"""
                .formatted(code, loginId, PASSWORD, SELF_VERSION));
    }

    protected ResultActions signUpJson(String ip, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/student-accounts")
                .with(request -> {
                    request.setRemoteAddr(ip);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    protected ResultActions loginWith(String loginId, String password) throws Exception {
        return mockMvc.perform(AuthRequests.login(loginId, password));
    }

    /** 로그인해서 받은 액세스 토큰 */
    protected String accessToken(String loginId, String password) throws Exception {
        String body = loginWith(loginId, password).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private static final long CONCURRENT_TIMEOUT_SECONDS = 30;

    /** 동시 요청 테스트: 호출들을 한꺼번에 돌려 결과를 순서대로. 30초 안에 안 끝나면 멈추지 않고 실패 */
    protected static <T> List<T> runAtOnce(List<Callable<T>> calls) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(calls.size());
        try {
            return executor.invokeAll(calls, CONCURRENT_TIMEOUT_SECONDS, TimeUnit.SECONDS).stream()
                    .map(StudentAccountApiTestSupport::result).toList();
        } finally {
            executor.shutdownNow(); // close()는 안 끝난 작업을 무한정 기다리므로 쓰지 않는다
        }
    }

    /** 동시 요청 테스트: Future의 결과 (실패·시간 초과는 테스트 실패로) */
    protected static <T> T result(Future<T> future) {
        try {
            return future.get(CONCURRENT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (CancellationException | TimeoutException e) {
            throw new AssertionError("동시 요청 " + CONCURRENT_TIMEOUT_SECONDS + "초 초과", e);
        } catch (InterruptedException | ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    protected void setBirthDate(Long studentId, LocalDate birthDate) {
        jdbcTemplate.update("UPDATE students SET birth_date = ? WHERE id = ?", birthDate, studentId);
    }

    protected Long accountUserId(Long studentId) {
        return jdbcTemplate.queryForObject("SELECT user_id FROM students WHERE id = ?", Long.class, studentId);
    }
}
