package com.seungwon.hrreward.global.auth;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.Set;

/**
 * 리프레시 토큰 쿠키를 쓰는 엔드포인트의 CSRF 방어 (설계 문서 2장).
 * 쿠키는 브라우저가 자동으로 붙이므로, 다른 출처의 페이지가 재발급·로그아웃을 시킬 수 있다.
 * SameSite=Strict는 다른 "사이트"만 막고 같은 사이트의 다른 출처(형제 하위 도메인 등)는 못 막는다.
 * 그래서 커스텀 헤더를 요구한다: 커스텀 헤더가 붙은 교차 출처 요청은 반드시 preflight를 거치고,
 * CORS 허용 출처가 아니면 브라우저가 본 요청을 보내지 않는다. 같은 출처의 웹은 헤더를 붙이기만 하면 된다.
 * 학원 태블릿 자격도 쿠키(hr_kiosk)라서 태블릿 API의 POST 전부에 같은 검사를 한다
 */
@RequiredArgsConstructor
public class AuthCsrfFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Requested-With";

    private static final Set<String> COOKIE_PATHS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/reissue",
            "/api/v1/auth/logout",
            "/api/v1/auth/logout-all");
    private static final String KIOSK_PREFIX = KioskCookies.PATH + "/";

    private final HandlerExceptionResolver resolver;

    /** 이 요청에 {@link #HEADER}가 필요한가: 쿠키를 쓰는 POST (API 문서도 이 기준으로 헤더를 적는다) */
    public static boolean requiresHeader(String method, String uri) {
        return HttpMethod.POST.matches(method) && (COOKIE_PATHS.contains(uri) || uri.startsWith(KIOSK_PREFIX));
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !requiresHeader(request.getMethod(), request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HEADER);
        if (header == null || header.isBlank()) {
            resolver.resolveException(request, response, null, new BusinessException(ErrorCode.CSRF_HEADER_MISSING));
            return;
        }
        chain.doFilter(request, response);
    }
}
