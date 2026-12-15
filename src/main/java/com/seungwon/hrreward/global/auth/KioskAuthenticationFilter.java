package com.seungwon.hrreward.global.auth;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;

import java.io.IOException;
import java.util.List;

/**
 * 학원 태블릿 자격 쿠키(hr_kiosk)로 인증한다 (권한 ROLE_KIOSK). 사용자 토큰으로 이미 인증된 요청은 건드리지 않는다.
 * 매 요청 DB에서 단말 상태를 확인하므로 원장이 사용 중지하면 다음 요청부터 401(D002), 잠기면 423(D003).
 * 경로와 상관없이 쿠키가 오면 확인한다: 쿠키를 다른 API에 붙여 보내도 ROLE_USER가 없어 403이 된다 (SecurityConfig).
 * 실패해도 여기서 응답하지 않고 에러 코드만 남긴다 (JwtAuthenticationFilter와 같음)
 */
@Slf4j
@RequiredArgsConstructor
public class KioskAuthenticationFilter extends OncePerRequestFilter {

    public static final String ROLE = "KIOSK";
    private static final List<SimpleGrantedAuthority> AUTHORITIES = List.of(new SimpleGrantedAuthority("ROLE_" + ROLE));

    private final KioskDeviceAuthenticator authenticator;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Cookie cookie = WebUtils.getCookie(request, KioskCookies.NAME);
        boolean alreadyAuthenticated = SecurityContextHolder.getContext().getAuthentication() != null;
        if (cookie != null && cookie.getValue() != null && !cookie.getValue().isBlank() && !alreadyAuthenticated) {
            try {
                KioskPrincipal principal = authenticator.authenticate(cookie.getValue());
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(principal, null, AUTHORITIES));
                SecurityContextHolder.setContext(context);
            } catch (BusinessException e) {
                request.setAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE, e.getErrorCode());
            } catch (DataAccessException e) {
                log.warn("[kiosk] 단말 상태를 확인할 수 없어 인증하지 않음: {}", e.getMessage());
                request.setAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE, ErrorCode.SESSION_CHECK_UNAVAILABLE);
            }
        }
        chain.doFilter(request, response);
    }
}
