package com.seungwon.hrreward.auth.service;

import com.seungwon.hrreward.auth.dto.request.LoginRequest;
import com.seungwon.hrreward.auth.dto.request.SignUpRequest;
import com.seungwon.hrreward.auth.dto.response.SignUpResponse;
import com.seungwon.hrreward.auth.dto.response.TokenResponse;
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
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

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
     * 비밀번호 무작위 대입 제한: 실패(A001)만 IP별·이메일+IP별·이메일별로 센다.
     * 계정이 없는 이메일도 똑같이 세고 똑같이 429를 주므로 제한 응답으로 가입 여부가 드러나지 않는다.
     * 막힌 요청은 비밀번호를 확인하지 않고 바로 429 (맞는 비밀번호여도). 성공하면 이메일+IP 카운터는 초기화한다
     */
    public TokenResponse login(LoginRequest request, String clientIp) {
        Limit byIp = new Limit(RateLimitPolicy.LOGIN_FAILURE_IP, clientIp);
        Limit byEmailAndIp = new Limit(RateLimitPolicy.LOGIN_FAILURE_EMAIL_IP, request.email() + "|" + clientIp);
        Limit byEmail = new Limit(RateLimitPolicy.LOGIN_FAILURE_EMAIL, request.email());
        FailureAttempt attempt = rateLimiter.beginFailureAttempt(byIp, byEmailAndIp, byEmail);

        Long userId;
        try {
            userId = userService.authenticate(request.email(), request.password());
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
        return issueTokens(userId);
    }

    /**
     * 로테이션: 기존 refresh token을 소비하고 새 토큰 쌍을 발급한다.
     * 이미 사용됐거나 만료된 토큰, 비밀번호 변경 등으로 세대가 바뀐 토큰은 거부된다.
     * 소비·세대 확인·새 토큰 저장은 RefreshTokenRepository.rotate 한 번(Lua)으로 처리해
     * 그 사이에 전체 로그아웃이 끼어들어 새 토큰이 살아남는 일이 없다 (이슈 #39)
     */
    public TokenResponse reissue(String refreshToken) {
        String tokenHash = SecureTokens.sha256(refreshToken);
        Long owner = refreshTokenRepository.findUserId(tokenHash)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN));
        // Lua 안에서는 DB를 읽을 수 없으므로 세대 캐시가 비어 있으면 미리 채운다
        sessionService.current(owner);

        String newRefreshToken = SecureTokens.generate();
        Rotation rotation = refreshTokenRepository.rotate(tokenHash, SecureTokens.sha256(newRefreshToken),
                jwtProperties.refreshTokenValidity());
        if (!rotation.rotated()) {
            throw new BusinessException(ErrorCode.INVALID_TOKEN);
        }
        String accessToken = jwtTokenProvider.createAccessToken(rotation.userId(), rotation.generation());
        return TokenResponse.of(accessToken, newRefreshToken, jwtTokenProvider.getAccessTokenValidity());
    }

    // 본인 토큰일 때만 삭제한다. 없거나 다른 사용자의 토큰이면 아무것도 하지 않는다 (멱등).
    public void logout(Long userId, String refreshToken) {
        String tokenHash = SecureTokens.sha256(refreshToken);
        refreshTokenRepository.findUserId(tokenHash)
                .filter(userId::equals)
                .ifPresent(owner -> refreshTokenRepository.delete(tokenHash, owner));
    }

    // 로그인 직후 발급. 이 사이에 세대가 올라가면 여기서 담은 세대가 낡은 값이 되어 두 토큰 모두 곧바로 거부된다
    private TokenResponse issueTokens(Long userId) {
        long generation = sessionService.current(userId);
        String accessToken = jwtTokenProvider.createAccessToken(userId, generation);
        String refreshToken = SecureTokens.generate();
        refreshTokenRepository.save(SecureTokens.sha256(refreshToken), userId, generation,
                jwtProperties.refreshTokenValidity());
        return TokenResponse.of(accessToken, refreshToken, jwtTokenProvider.getAccessTokenValidity());
    }
}
