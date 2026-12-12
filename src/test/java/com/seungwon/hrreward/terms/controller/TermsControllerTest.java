package com.seungwon.hrreward.terms.controller;

import com.seungwon.hrreward.auth.AccountApiTestSupport;
import com.seungwon.hrreward.terms.domain.TermsType;
import com.seungwon.hrreward.terms.dto.response.TermsResponse;
import com.seungwon.hrreward.terms.service.TermsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TermsControllerTest extends AccountApiTestSupport {

    private static final String EMAIL = "user@test.com";

    @Autowired
    private TermsService termsService;

    @Test
    void currentTermsArePublic() throws Exception {
        mockMvc.perform(get("/api/v1/terms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].type", contains("SERVICE", "PRIVACY")))
                .andExpect(jsonPath("$[*].version", contains(TERMS_VERSION, TERMS_VERSION)))
                .andExpect(jsonPath("$[*].required", contains(true, true)))
                .andExpect(jsonPath("$[0].title").value("서비스 이용약관"))
                .andExpect(jsonPath("$[0].effectiveAt").value("2026-12-01T00:00:00"));
    }

    @Test
    void signUpRecordsAgreementsAtClockTime() throws Exception {
        now("2026-12-20T10:30:00");

        Long userId = signUpOk(EMAIL);

        List<Map<String, Object>> rows = jdbcTemplate.queryForList("""
                SELECT t.type, t.version, a.agreed_at FROM user_terms_agreements a
                JOIN terms t ON t.id = a.terms_id WHERE a.user_id = ? ORDER BY t.type
                """, userId);
        assertThat(rows).extracting(r -> r.get("type")).containsExactly("PRIVACY", "SERVICE");
        assertThat(rows).extracting(r -> r.get("version")).containsOnly(TERMS_VERSION);
        assertThat(rows).extracting(r -> r.get("agreed_at"))
                .containsOnly(LocalDateTime.parse("2026-12-20T10:30:00"));
    }

    @Test
    void missingRequiredTermsIsRejected() throws Exception {
        signUp(EMAIL, "[{\"type\":\"SERVICE\",\"version\":\"2026-12-01\"}]")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("A009"));

        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM users", Integer.class)).isZero();
        assertThat(emailSender.sent()).isEmpty();
    }

    @Test
    void agreedTermsIsRequiredField() throws Exception {
        postJson("/api/v1/auth/signup", """
                {"email":"user@test.com","password":"password123!","name":"홍길동","phone":"01012345678"}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("C001"))
                .andExpect(jsonPath("$.errors[0].field").value("agreedTerms"));
    }

    @Test
    void revisedTermsTakeEffectAtEffectiveTime() throws Exception {
        insertTerms("SERVICE", "2027-01-01", "2027-01-01 00:00:00");

        // 시행 전: 기존 버전으로 가입할 수 있고 목록도 기존 버전
        now("2026-12-31T23:59:00");
        mockMvc.perform(get("/api/v1/terms")).andExpect(jsonPath("$[0].version").value(TERMS_VERSION));
        signUpOk(EMAIL);

        // 시행 후: 화면을 열어 둔 사이 개정된 것과 같은 상황 → 409, 목록은 새 버전
        now("2027-01-01T00:00:00");
        signUp("late@test.com", AGREED_TERMS)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("A010"));
        mockMvc.perform(get("/api/v1/terms"))
                .andExpect(jsonPath("$[0].version").value("2027-01-01"))
                .andExpect(jsonPath("$[1].version").value(TERMS_VERSION));
        signUp("late@test.com", """
                [{"type":"SERVICE","version":"2027-01-01"},{"type":"PRIVACY","version":"2026-12-01"}]""")
                .andExpect(status().isCreated());
    }

    @Test
    void missingRequiredTermsAfterRevisionAreListed() throws Exception {
        now("2026-12-20T00:00:00");
        Long userId = signUpOk(EMAIL);
        assertThat(termsService.getMissingRequiredTerms(userId)).isEmpty();

        insertTerms("PRIVACY", "2027-01-01", "2027-01-01 00:00:00");
        now("2027-01-02T00:00:00");

        assertThat(termsService.getMissingRequiredTerms(userId))
                .extracting(TermsResponse::type, TermsResponse::version)
                .containsExactly(tuple(TermsType.PRIVACY, "2027-01-01"));
    }

    private void insertTerms(String type, String version, String effectiveAt) {
        jdbcTemplate.update("""
                INSERT INTO terms (type, version, title, required, effective_at, created_at)
                VALUES (?, ?, '개정 약관', TRUE, ?, NOW(6))
                """, type, version, effectiveAt);
    }
}
