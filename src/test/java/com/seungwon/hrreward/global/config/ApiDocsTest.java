package com.seungwon.hrreward.global.config;

import com.seungwon.hrreward.TestcontainersConfiguration;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// API 문서 (springdoc): local 프로필에서만 켜지고 로그인 없이 조회된다. 운영 기본 설정에서는 문서가 없고,
// 문서 경로가 permitAll에도 들어가지 않는다 (실수로 켜도 두 겹으로 막힌다)
class ApiDocsTest {

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @Import(TestcontainersConfiguration.class)
    class OnLocalProfile { // 테스트 기본 프로필 = local

        @Autowired
        private MockMvc mockMvc;

        @Test
        void docsAreReadableWithoutLoggingIn() throws Exception {
            mockMvc.perform(get("/v3/api-docs"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.info.title").value("HR Reward API"))
                    .andExpect(jsonPath("$.tags[*].name").value(hasItems("인증", "매장", "학생·수업", "태블릿", "보호자")))
                    .andExpect(jsonPath("$.components.schemas.ErrorResponse.properties.code").exists())
                    .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
                    .andExpect(jsonPath("$.components.securitySchemes.kioskCookie.name").value("hr_kiosk"));
            mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
        }

        @Test
        void operationsAreTaggedByDomainWithAuthAndErrorShape() throws Exception {
            String students = "$.paths['/api/v1/stores/{storeId}/students'].get";
            String login = "$.paths['/api/v1/auth/login'].post";
            mockMvc.perform(get("/v3/api-docs"))
                    // 공개 API는 인증 없음, 사람 API는 JWT, 태블릿 API는 쿠키
                    .andExpect(jsonPath(login + ".tags[0]").value("인증"))
                    .andExpect(jsonPath(login + ".security", hasSize(0)))
                    .andExpect(jsonPath(students + ".tags[0]").value("학생·수업"))
                    .andExpect(jsonPath(students + ".security[0].bearerAuth").exists())
                    .andExpect(jsonPath("$.paths['/api/v1/guardian/children'].get.tags[0]").value("보호자"))
                    .andExpect(jsonPath("$.paths['/api/v1/kiosk/lookup'].post.security[0].kioskCookie").exists())
                    // 쿠키를 쓰는 POST에는 CSRF 헤더가 필수로 적혀 있다 (그 밖에는 없다)
                    .andExpect(jsonPath(login + ".parameters[?(@.name == 'X-Requested-With')].required").value(hasItems(true)))
                    .andExpect(jsonPath(students + ".parameters[*].name").value(not(hasItems("X-Requested-With"))))
                    // 공통 에러 응답
                    .andExpect(jsonPath(students + ".responses['4XX'].content['application/json'].schema['$ref']")
                            .value("#/components/schemas/ErrorResponse"));
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    @Import(TestcontainersConfiguration.class)
    @ActiveProfiles("docs-off") // local이 아닌 프로필 = 운영 기본 설정 (application.yaml만)
    class OnDefaultSettings {

        @Autowired
        private MockMvc mockMvc;

        @Test
        void docsAreOffAndNotOpenedInSecurity() throws Exception {
            // permitAll이 없으므로 로그인 안 한 요청은 인증 단계에서 막힌다 (문서가 켜져 있었어도 볼 수 없다)
            mockMvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
            mockMvc.perform(get("/swagger-ui/index.html")).andExpect(status().isUnauthorized());
        }
    }
}
