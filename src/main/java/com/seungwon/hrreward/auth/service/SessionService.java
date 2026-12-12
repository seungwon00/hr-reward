package com.seungwon.hrreward.auth.service;

import com.seungwon.hrreward.auth.repository.RefreshTokenRepository;
import com.seungwon.hrreward.auth.repository.SessionGenerationRepository;
import com.seungwon.hrreward.global.auth.SessionGenerations;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 세션 세대 (이슈 #39). 토큰은 발급 당시 세대를 담고, 재발급·요청 인증 때 현재 세대와 같아야 한다.
 * 세대를 올리면({@link #endAllSessions}) 그 사용자의 모든 리프레시·액세스 토큰이 즉시 무효가 된다.
 * 원본은 DB(users.session_generation), Redis(auth:gen:{userId})는 매 요청 조회용 캐시
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class SessionService implements SessionGenerations {

    private final SessionGenerationRepository generationRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final UserService userService;

    // Redis에 없으면(첫 조회, Redis 초기화) DB에서 읽어 채운다. 없는 사용자면 토큰이 무효.
    // 모든 인증 요청이 부르므로 트랜잭션을 새로 열지 않는다(SUPPORTS): 캐시 적중이면 DB 커넥션을 쓰지 않음
    @Override
    @Transactional(propagation = Propagation.SUPPORTS)
    public long current(Long userId) {
        return generationRepository.find(userId).orElseGet(() -> {
            long generation = userService.findSessionGeneration(userId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TOKEN));
            generationRepository.fillIfAbsent(userId, generation);
            return generation;
        });
    }

    /**
     * 그 사용자의 모든 세션을 끝낸다. 비밀번호 변경에서 쓰고, "모든 기기에서 로그아웃"·회원 탈퇴도 이 메서드를 부르면 된다.
     * 호출한 쪽 트랜잭션 안에서(커밋 전에) Redis 세대를 먼저 올린다: 커밋이 실패해도 결과는 "로그아웃만 됨"으로 안전한 쪽.
     * 리프레시 토큰 삭제는 세대 확인만으로도 충분하지만, 남은 키를 바로 정리하려고 함께 한다
     */
    @Transactional
    public void endAllSessions(Long userId) {
        long cached = generationRepository.find(userId).orElse(0L);
        long next = userService.advanceSessionGeneration(userId, cached);
        generationRepository.raiseTo(userId, next);
        refreshTokenRepository.deleteAllByUserId(userId);
    }
}
