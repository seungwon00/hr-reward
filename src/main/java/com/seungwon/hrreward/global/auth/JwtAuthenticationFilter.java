package com.seungwon.hrreward.global.auth;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.user.domain.AccountType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

// Bearer 토큰이 유효하고 토큰의 세션 세대가 현재 세대와 같으면 userId를 principal로 인증 처리한다 (권한 ROLE_USER).
// 토큰에 이메일 인증됨(ev)이 담겨 있으면 ROLE_VERIFIED도 준다: 인증 전에는 내 정보·인증 코드 API만 쓸 수 있다.
// 학생 계정(at=CHILD)은 ROLE_CHILD만 준다: 학생 조회 API·내 정보·모든 기기 로그아웃만 (SecurityConfig).
// 학원 태블릿(ROLE_KIOSK)은 /api/v1/kiosk/**만 (SecurityConfig).
// 세대가 다르면(비밀번호 변경 등으로 모든 세션이 끝남) A011, 세대를 확인할 수 없으면(Redis·DB 장애) C009(503).
// 확인할 수 없을 때 통과시키지 않는다: 끝난 세션이 장애 동안 다시 살아나지 않게.
// 토큰이 잘못돼도 여기서 응답하지 않고 에러 코드만 남긴다: 인증이 필요 없는 경로는 그대로 통과하고,
// 인증이 필요한 경로는 JwtAuthenticationEntryPoint가 그 코드로 401을 내려준다.
@Slf4j
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    static final String AUTH_ERROR_ATTRIBUTE = JwtAuthenticationFilter.class.getName() + ".ERROR";
    public static final String ROLE = "USER";
    public static final String VERIFIED_ROLE = "VERIFIED";
    public static final String CHILD_ROLE = "CHILD";
    private static final List<SimpleGrantedAuthority> UNVERIFIED_AUTHORITIES =
            List.of(new SimpleGrantedAuthority("ROLE_" + ROLE));
    private static final List<SimpleGrantedAuthority> VERIFIED_AUTHORITIES =
            List.of(new SimpleGrantedAuthority("ROLE_" + ROLE), new SimpleGrantedAuthority("ROLE_" + VERIFIED_ROLE));
    private static final List<SimpleGrantedAuthority> CHILD_AUTHORITIES =
            List.of(new SimpleGrantedAuthority("ROLE_" + CHILD_ROLE));
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenProvider jwtTokenProvider;
    private final SessionGenerations sessionGenerations;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            try {
                JwtTokenProvider.AccessToken token = jwtTokenProvider.parse(header.substring(BEARER_PREFIX.length()));
                if (token.generation() != sessionGenerations.current(token.userId())) {
                    throw new BusinessException(ErrorCode.SESSION_EXPIRED);
                }
                Long userId = token.userId();
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                var authorities = token.accountType() == AccountType.CHILD ? CHILD_AUTHORITIES
                        : token.emailVerified() ? VERIFIED_AUTHORITIES : UNVERIFIED_AUTHORITIES;
                context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(userId, null, authorities));
                SecurityContextHolder.setContext(context);
            } catch (BusinessException e) {
                request.setAttribute(AUTH_ERROR_ATTRIBUTE, e.getErrorCode());
            } catch (DataAccessException e) {
                log.warn("[auth] 세션 세대를 확인할 수 없어 인증하지 않음: {}", e.getMessage());
                request.setAttribute(AUTH_ERROR_ATTRIBUTE, ErrorCode.SESSION_CHECK_UNAVAILABLE);
            }
        }
        chain.doFilter(request, response);
    }
}
