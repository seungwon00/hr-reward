package com.seungwon.hrreward.auth.service;

import com.seungwon.hrreward.auth.dto.request.LoginRequest;
import com.seungwon.hrreward.auth.dto.request.SignUpRequest;
import com.seungwon.hrreward.auth.dto.response.SignUpResponse;
import com.seungwon.hrreward.auth.repository.RefreshTokenRepository;
import com.seungwon.hrreward.auth.repository.RefreshTokenRepository.Rotation;
import com.seungwon.hrreward.global.auth.JwtProperties;
import com.seungwon.hrreward.global.auth.JwtTokenProvider;
import com.seungwon.hrreward.global.auth.SecureTokens;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.global.ratelimit.FailureAttempt;
import com.seungwon.hrreward.global.ratelimit.RateLimitPolicy;
import com.seungwon.hrreward.global.ratelimit.RateLimiter;
import com.seungwon.hrreward.global.ratelimit.RateLimiter.Limit;
import com.seungwon.hrreward.terms.service.TermsService;
import com.seungwon.hrreward.user.domain.User;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AuthService {

    private final UserService userService;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProperties jwtProperties;
    private final TermsService termsService;
    private final EmailVerificationService emailVerificationService;
    private final RateLimiter rateLimiter;
    private final SessionService sessionService;

    // 가입, 약관 동의 기록, 인증 코드 발급을 한 트랜잭션으로. 인증 메일은 커밋된 뒤에만 나간다
    @Transactional
    public SignUpResponse signUp(SignUpRequest request, String clientIp) {
        rateLimiter.check(RateLimitPolicy.SIGN_UP_IP, clientIp);
        Long userId = userService.signUp(request.email(), request.password(), request.name(), request.phone());
        termsService.recordSignUpAgreements(userId, request.agreedTerms());
        emailVerificationService.sendForNewUser(userId, request.email(), request.name());
        return new SignUpResponse(userId);
    }

    /**
     * 비밀번호 무작위 대입 제한: 실패(A001)만 IP별·식별자+IP별·식별자별로 센다.
     * 식별자는 이메일 또는 학생 계정의 로그인 ID(@ 없음). trim·소문자로 맞춘 값으로 찾고 센다
     * (DB 조회는 원래 대소문자를 구분하지 않으므로 바뀌는 건 제한 칸이 하나로 합쳐지는 것뿐).
     * 계정이 없는 식별자도 똑같이 세고 똑같이 429를 주므로 제한 응답으로 가입 여부가 드러나지 않는다.
     * 막힌 요청은 비밀번호를 확인하지 않고 바로 429 (맞는 비밀번호여도). 성공하면 식별자+IP 카운터는 초기화한다
     */
    public IssuedTokens login(LoginRequest request, String clientIp) {
        String identifier = request.email().trim().toLowerCase(Locale.ROOT);
        Limit byIp = new Limit(RateLimitPolicy.LOGIN_FAILURE_IP, clientIp);
        Limit byEmailAndIp = new Limit(RateLimitPolicy.LOGIN_FAILURE_EMAIL_IP, identifier + "|" + clientIp);
        Limit byEmail = new Limit(RateLimitPolicy.LOGIN_FAILURE_EMAIL, identifier);
        FailureAttempt attempt = rateLimiter.beginFailureAttempt(byIp, byEmailAndIp, byEmail);

        Long userId;
        try {
            userId = userService.authenticate(identifier, request.password());
        } catch (BusinessException e) {
            if (e.getErrorCode() != ErrorCode.INVALID_CREDENTIALS) {
                attempt.notCounted();
            }
            throw e;
        } catch (RuntimeException e) {
            attempt.notCounted();
            throw e;
        }
        attempt.succeeded(byEmailAndIp);
        return issueTokens(userId, request.rememberMe());
    }

    /**
     * 로테이션: 기존 refresh token을 소비하고 새 토큰 쌍을 발급한다.
     * 이미 사용됐거나 만료된 토큰, 비밀번호 변경 등으로 세대가 바뀐 토큰은 거부된다.
     * 소비·세대 확인·새 토큰 저장은 RefreshTokenRepository.rotate 한 번(Lua)으로 처리해
     * 그 사이에 전체 로그아웃이 끼어들어 새 토큰이 살아남는 일이 없다 (이슈 #39).
     * 새 토큰의 "로그인 유지" 여부는 기존 토큰을 따른다 (쿠키에는 값만 오므로 서버가 기억한다)
     */
    public IssuedTokens reissue(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
        String tokenHash = SecureTokens.sha256(refreshToken);
        Long owner = refreshTokenRepository.findUserId(tokenHash)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN));
        // Lua 안에서는 DB를 읽을 수 없으므로 세대 캐시가 비어 있으면 미리 채운다
        sessionService.current(owner);

        String newRefreshToken = SecureTokens.generate();
        Rotation rotation = refreshTokenRepository.rotate(tokenHash, SecureTokens.sha256(newRefreshToken),
                jwtProperties.refreshTokenValidity(true), jwtProperties.refreshTokenValidity(false));
        if (!rotation.rotated()) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
        // 이메일 인증 여부·계정 종류는 DB에서 읽는다: 이메일 인증을 마친 뒤 재발급하면 ev=true가 담기고,
        // 학생 계정 도입 전에 받은 리프레시 토큰(클레임 없는 불투명 값)도 그 사용자의 계정 종류대로 at이 담긴다
        User user = userService.getActive(rotation.userId());
        String accessToken = jwtTokenProvider.createAccessToken(rotation.userId(), rotation.generation(),
                user.isEmailVerified(), user.getAccountType());
        return new IssuedTokens(accessToken, newRefreshToken, rotation.persistent(), jwtTokenProvider.getAccessTokenValidity());
    }

    // 쿠키의 토큰을 지운다. 토큰을 가진 것 자체가 증명이라 액세스 토큰은 필요 없다 (만료돼도 로그아웃할 수 있게).
    // 없거나 이미 쓴 토큰이면 아무것도 하지 않는다 (멱등)
    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        String tokenHash = SecureTokens.sha256(refreshToken);
        refreshTokenRepository.findUserId(tokenHash)
                .ifPresent(owner -> refreshTokenRepository.delete(tokenHash, owner));
    }

    // 모든 기기에서 로그아웃: 세대를 올려 이 사용자의 모든 리프레시·액세스 토큰을 즉시 끝낸다
    @Transactional
    public void logoutAll(Long userId) {
        sessionService.endAllSessions(userId);
    }

    // 로그인 직후 발급. 이 사이에 세대가 올라가면 여기서 담은 세대가 낡은 값이 되어 두 토큰 모두 곧바로 거부된다
    private IssuedTokens issueTokens(Long userId, boolean persistent) {
        long generation = sessionService.current(userId);
        User user = userService.getActive(userId);
        String accessToken = jwtTokenProvider.createAccessToken(userId, generation, user.isEmailVerified(),
                user.getAccountType());
        String refreshToken = SecureTokens.generate();
        refreshTokenRepository.save(SecureTokens.sha256(refreshToken), userId, generation, persistent,
                jwtProperties.refreshTokenValidity(persistent));
        return new IssuedTokens(accessToken, refreshToken, persistent, jwtTokenProvider.getAccessTokenValidity());
    }
}
