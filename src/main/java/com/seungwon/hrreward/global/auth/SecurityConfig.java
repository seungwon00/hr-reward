package com.seungwon.hrreward.global.auth;

import com.seungwon.hrreward.global.config.CorsProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.time.Duration;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties({JwtProperties.class, CorsProperties.class, RefreshCookieProperties.class})
public class SecurityConfig {

    /** 로그인 없이 쓰는 GET */
    public static final String[] PUBLIC_GET_PATHS = {"/actuator/health", "/api/v1/terms",
            // 학생 본인 가입 화면의 안내·동의 문안
            "/api/v1/student-accounts/consent-form"};

    /** 로그인 없이 쓰는 POST */
    public static final String[] PUBLIC_POST_PATHS = {
            "/api/v1/auth/signup",
            "/api/v1/auth/login",
            "/api/v1/auth/reissue",
            // 쿠키의 리프레시 토큰이 곧 증명. 액세스 토큰이 만료돼도 로그아웃할 수 있게
            "/api/v1/auth/logout",
            "/api/v1/auth/password-reset/request",
            "/api/v1/auth/password-reset/confirm",
            // 학원 태블릿 연결: 원장이 발급한 1회용 코드가 증명 (틀린 코드는 IP별 제한)
            KioskCookies.PATH + "/pair",
            // 만 14세 이상 학생의 본인 가입: 원장이 발급한 1회용 학생 연결 코드가 증명 (틀린 코드는 IP별 제한)
            "/api/v1/student-accounts"};

    /** API 문서(springdoc) 경로. 문서가 켜져 있을 때만 로그인 없이 연다 */
    static final String[] API_DOCS_PATHS = {"/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**"};

    /**
     * API 문서가 켜져 있나 (local 프로필만 true, 운영 기본값 false). 꺼져 있으면 문서 경로를 permitAll에 넣지 않는다 —
     * 운영에서 springdoc을 실수로 켜도 로그인 없이는 볼 수 없게 두 겹으로 막는다
     */
    @Value("${springdoc.api-docs.enabled:false}")
    private boolean apiDocsEnabled;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtTokenProvider jwtTokenProvider,
                                                   SessionGenerations sessionGenerations,
                                                   JwtAuthenticationEntryPoint entryPoint,
                                                   KioskDeviceAuthenticator kioskDeviceAuthenticator,
                                                   @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver)
            throws Exception {
        http
                // corsConfigurationSource 빈을 사용. 인증 전에 preflight(OPTIONS)를 처리한다
                .cors(Customizer.withDefaults())
                // 세션·폼 기반 CSRF 보호는 쓰지 않는다. 리프레시 토큰 쿠키를 쓰는 경로만 AuthCsrfFilter가 막는다
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    if (apiDocsEnabled) {
                        // 문서 조회만 연다. 문서에서 부르는 API는 아래 규칙 그대로 인증이 필요하다
                        auth.requestMatchers(HttpMethod.GET, API_DOCS_PATHS).permitAll();
                    }
                    auth
                            .requestMatchers(HttpMethod.GET, PUBLIC_GET_PATHS).permitAll()
                            .requestMatchers(HttpMethod.POST, PUBLIC_POST_PATHS).permitAll()
                            // 주체를 경로로 나눈다 (설계 academy.md 4.1): 태블릿은 태블릿 API만, 사람은 그 밖의 API만.
                            // 기존 컨트롤러는 principal을 Long userId로 받으므로 단말 주체가 아예 닿지 않게 필터 체인에서 막는다
                            .requestMatchers(KioskCookies.PATH + "/**").hasRole(KioskAuthenticationFilter.ROLE)
                            // 이메일 인증 전에도 쓸 수 있는 API: 내 정보(인증 여부 확인), 인증 코드 발송·확인, 모든 기기에서 로그아웃.
                            // 학생 계정(ROLE_CHILD)은 내 정보·모든 기기에서 로그아웃만 (이메일이 없어 인증 코드 API는 403 A013)
                            .requestMatchers(HttpMethod.GET, "/api/v1/users/me")
                            .hasAnyRole(JwtAuthenticationFilter.ROLE, JwtAuthenticationFilter.CHILD_ROLE)
                            .requestMatchers("/api/v1/auth/email-verification/**").hasRole(JwtAuthenticationFilter.ROLE)
                            .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout-all")
                            .hasAnyRole(JwtAuthenticationFilter.ROLE, JwtAuthenticationFilter.CHILD_ROLE)
                            // 학생 조회 API는 학생 계정 전용. 일반 계정은 인증했어도 403
                            .requestMatchers("/api/v1/me/student/**").hasRole(JwtAuthenticationFilter.CHILD_ROLE)
                            // 그 밖의 사용자 API는 이메일 인증을 마쳐야 한다. 인증 전이면 403 A008, 학생 계정이면 403 A013 (JwtAuthenticationEntryPoint)
                            .anyRequest().hasRole(JwtAuthenticationFilter.VERIFIED_ROLE);
                })
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(entryPoint))
                // @Component로 등록하면 서블릿 필터로도 자동 등록돼 두 번 실행되므로 여기서만 생성.
                // CSRF 검사는 CORS 다음(preflight는 CorsFilter가 먼저 응답)
                .addFilterAfter(new AuthCsrfFilter(resolver), CorsFilter.class)
                .addFilterBefore(new JwtAuthenticationFilter(jwtTokenProvider, sessionGenerations),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterAfter(new KioskAuthenticationFilter(kioskDeviceAuthenticator), JwtAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(CorsProperties corsProperties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(corsProperties.allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, AuthCsrfFilter.HEADER));
        // 리프레시 토큰 쿠키(/api/v1/auth)를 웹과 API가 다른 출처일 때도 주고받을 수 있게.
        // 허용 출처는 정확한 주소만 (credentials와 함께 * 나 패턴을 쓰면 CSRF 방어가 뚫린다)
        config.setAllowCredentials(true);
        config.setMaxAge(Duration.ofHours(1));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
