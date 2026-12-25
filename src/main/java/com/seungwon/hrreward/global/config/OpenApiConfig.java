package com.seungwon.hrreward.global.config;

import com.seungwon.hrreward.global.auth.AuthCsrfFilter;
import com.seungwon.hrreward.global.auth.KioskCookies;
import com.seungwon.hrreward.global.auth.SecurityConfig;
import com.seungwon.hrreward.global.exception.ErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * API 문서 (springdoc). local 프로필에서만 켜진다 ({@code springdoc.api-docs.enabled}). 문서만 만들고 API 동작은 바꾸지 않는다.
 * 컨트롤러에 문서용 애너테이션을 붙이지 않고 여기서 한 번에 정한다:
 * 도메인 패키지 → 태그, 공통 에러 응답(ErrorResponse), 경로별 인증 방식(SecurityConfig와 같은 목록), CSRF 헤더
 */
@Configuration
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
public class OpenApiConfig {

    static final String BEARER = "bearerAuth";
    static final String KIOSK_COOKIE = "kioskCookie";
    private static final String ERROR_SCHEMA = "ErrorResponse";

    /** 패키지(com.seungwon.hrreward.{이름}) → 태그. 이 순서대로 문서에 보인다 */
    private static final Map<String, String> TAGS = new LinkedHashMap<>();

    static {
        TAGS.put("auth", "인증");
        TAGS.put("user", "내 정보");
        TAGS.put("terms", "약관");
        TAGS.put("store", "매장");
        TAGS.put("schedule", "근무표");
        TAGS.put("shiftswap", "대타");
        TAGS.put("attendance", "출퇴근");
        TAGS.put("closing", "근태 마감");
        TAGS.put("reward", "보상");
        TAGS.put("coupon", "쿠폰");
        TAGS.put("payroll", "급여");
        TAGS.put("student", "학생·수업");
        TAGS.put("studentattendance", "학생 출석");
        TAGS.put("studentpoint", "학생 포인트");
        TAGS.put("kiosk", "태블릿");
        TAGS.put("guardian", "보호자");
    }

    private static final String DESCRIPTION = """
            소규모 매장·학원용 근태 + 보상 API.

            **인증**
            - 사람(사장·직원·원장·보호자): `POST /api/v1/auth/login`으로 받은 `accessToken`을 `Authorization: Bearer …`로 보낸다 (Authorize → bearerAuth).
              이메일 인증 전에는 대부분의 API가 403 `A008`.
            - 리프레시 토큰은 HttpOnly 쿠키(`/api/v1/auth`)로만 오간다. 재발급은 `POST /api/v1/auth/reissue`.
            - 학원 태블릿: `POST /api/v1/kiosk/pair`가 심는 `hr_kiosk` 쿠키로 `/api/v1/kiosk/**`만 쓴다 (사람 토큰으로는 못 쓴다).

            **CSRF 헤더**: 쿠키를 쓰는 POST(로그인·재발급·로그아웃·모든 기기 로그아웃, 태블릿 POST)에는
            `X-Requested-With` 헤더(값은 아무거나, 예: `XMLHttpRequest`)가 필요하다. 없으면 403 `A012`.

            **에러 응답**: 모든 4xx는 `ErrorResponse { code, message, errors[] }`. `code`가 원인을 나타낸다(예: `E001` 학생 없음).
            """;

    @Bean
    public OpenAPI hrRewardOpenApi() {
        return new OpenAPI()
                .info(new Info().title("HR Reward API").version("v1").description(DESCRIPTION))
                .components(new Components()
                        .addSecuritySchemes(BEARER, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")
                                .description("로그인 응답의 accessToken"))
                        .addSecuritySchemes(KIOSK_COOKIE, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE).name(KioskCookies.NAME)
                                .description("학원 태블릿 자격 (POST /api/v1/kiosk/pair가 심는다)")));
    }

    /** 컨트롤러 패키지로 태그를 정한다 (컨트롤러마다 @Tag를 붙이지 않는다) */
    @Bean
    public OperationCustomizer domainTagCustomizer() {
        return (operation, handlerMethod) -> {
            String[] parts = handlerMethod.getBeanType().getPackageName().split("\\.");
            String domain = parts.length > 3 ? parts[3] : "";
            operation.setTags(List.of(TAGS.getOrDefault(domain, domain)));
            return operation;
        };
    }

    /** 태그 순서, 공통 에러 스키마, 경로별 인증 방식, CSRF 헤더 */
    @Bean
    public OpenApiCustomizer commonResponsesCustomizer() {
        return openApi -> {
            openApi.setTags(TAGS.values().stream().map(name -> new Tag().name(name)).toList());
            ModelConverters.getInstance().readAll(ErrorResponse.class)
                    .forEach((name, schema) -> openApi.getComponents().addSchemas(name, schema));
            Schema<?> errorRef = new Schema<>().$ref("#/components/schemas/" + ERROR_SCHEMA);
            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().forEach((path, item) -> item.readOperationsMap().forEach((method, operation) -> {
                ApiResponses responses = operation.getResponses() == null ? new ApiResponses() : operation.getResponses();
                responses.addApiResponse("4XX", new ApiResponse().description("에러 (code·message)")
                        .content(new Content().addMediaType("application/json", new MediaType().schema(errorRef))));
                operation.setResponses(responses);
                operation.setSecurity(security(method, path));
                if (AuthCsrfFilter.requiresHeader(method.name(), path)) {
                    operation.addParametersItem(new HeaderParameter().name(AuthCsrfFilter.HEADER).required(true)
                            .description("CSRF 방어용 헤더. 값은 아무거나").schema(new StringSchema()._default("XMLHttpRequest")));
                }
            }));
        };
    }

    // SecurityConfig와 같은 기준: 공개 경로는 인증 없음, 태블릿 경로는 쿠키, 나머지는 JWT
    private static List<SecurityRequirement> security(PathItem.HttpMethod method, String path) {
        boolean open = (method == PathItem.HttpMethod.GET && Arrays.asList(SecurityConfig.PUBLIC_GET_PATHS).contains(path))
                || (method == PathItem.HttpMethod.POST && Arrays.asList(SecurityConfig.PUBLIC_POST_PATHS).contains(path));
        if (open) {
            return List.of();
        }
        String scheme = path.startsWith(KioskCookies.PATH + "/") ? KIOSK_COOKIE : BEARER;
        return List.of(new SecurityRequirement().addList(scheme));
    }
}
