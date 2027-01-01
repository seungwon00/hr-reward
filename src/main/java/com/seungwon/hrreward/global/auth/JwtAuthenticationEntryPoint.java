package com.seungwon.hrreward.global.auth;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

// 시큐리티 필터 단계의 401/403도 GlobalExceptionHandler를 거쳐 같은 ErrorResponse 형식으로 응답한다.
// 로그인했지만 이메일 인증 전(ROLE_USER만 있음)이라 막힌 403은 EMAIL_NOT_VERIFIED(A008)로,
// 학생 계정(ROLE_CHILD)이라 막힌 403은 CHILD_ACCOUNT_RESTRICTED(A013)로 알려 준다.
@Component
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final HandlerExceptionResolver resolver;

    public JwtAuthenticationEntryPoint(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException e) {
        ErrorCode errorCode = request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE) instanceof ErrorCode code
                ? code
                : ErrorCode.UNAUTHORIZED;
        resolver.resolveException(request, response, null, new BusinessException(errorCode));
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException e) {
        resolver.resolveException(request, response, null,
                new BusinessException(deniedCode(SecurityContextHolder.getContext().getAuthentication())));
    }

    private static ErrorCode deniedCode(Authentication authentication) {
        if (authentication == null) {
            return ErrorCode.FORBIDDEN;
        }
        var roles = AuthorityUtils.authorityListToSet(authentication.getAuthorities());
        if (roles.contains("ROLE_" + JwtAuthenticationFilter.CHILD_ROLE)) {
            return ErrorCode.CHILD_ACCOUNT_RESTRICTED;
        }
        if (roles.contains("ROLE_" + JwtAuthenticationFilter.ROLE)
                && !roles.contains("ROLE_" + JwtAuthenticationFilter.VERIFIED_ROLE)) {
            return ErrorCode.EMAIL_NOT_VERIFIED;
        }
        return ErrorCode.FORBIDDEN;
    }
}
