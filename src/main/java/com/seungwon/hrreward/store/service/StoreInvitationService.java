package com.seungwon.hrreward.store.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreInvitation;
import com.seungwon.hrreward.store.dto.request.InvitationIssueRequest;
import com.seungwon.hrreward.store.dto.response.InvitationResponse;
import com.seungwon.hrreward.store.repository.StoreInvitationRepository;
import com.seungwon.hrreward.store.repository.StoreRepository;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StoreInvitationService {

    // 헷갈리는 문자(0/O, 1/I/L) 제외. 31^8 ≈ 8.5 × 10^11
    private static final char[] CODE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ".toCharArray();
    private static final int CODE_LENGTH = 8;
    private static final int MAX_CODE_ATTEMPTS = 5;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final StoreInvitationRepository invitationRepository;
    private final StoreRepository storeRepository;
    private final UserService userService;

    public InvitationResponse getActive(Long storeId) {
        return InvitationResponse.from(findActive(storeId));
    }

    // 발급과 재발급을 겸한다. 활성 코드가 있으면 폐기하고 새로 발급한다 (매장당 활성 코드 1개)
    @Transactional
    public InvitationResponse issue(Long storeId, Long userId, InvitationIssueRequest request) {
        Store store = storeRepository.getReferenceById(storeId);
        LocalDateTime now = LocalDateTime.now();

        invitationRepository.findByActiveStoreId(storeId).ifPresent(previous -> {
            previous.revoke(now);
            // Hibernate는 flush 시 INSERT를 UPDATE보다 먼저 실행한다.
            // 폐기 UPDATE를 먼저 반영하지 않으면 새 INSERT가 uk_store_invitations_active_store를 위반한다
            invitationRepository.flush();
        });

        StoreInvitation invitation = StoreInvitation.issue(store, userService.getReference(userId),
                generateUniqueCode(), request.maxUses(), now.plusDays(request.expiresInDaysOrDefault()));
        try {
            invitationRepository.saveAndFlush(invitation);
        } catch (DataIntegrityViolationException e) {
            // 다른 관리자가 동시에 발급해 활성 코드가 이미 생긴 경우
            throw new BusinessException(ErrorCode.INVITATION_CONFLICT);
        }
        return InvitationResponse.from(invitation);
    }

    @Transactional
    public void revoke(Long storeId) {
        findActive(storeId).revoke(LocalDateTime.now());
    }

    private StoreInvitation findActive(Long storeId) {
        return invitationRepository.findByActiveStoreId(storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVITATION_NOT_FOUND));
    }

    private String generateUniqueCode() {
        for (int attempt = 0; attempt < MAX_CODE_ATTEMPTS; attempt++) {
            String code = randomCode();
            if (!invitationRepository.existsByCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("초대 코드 생성 실패: 충돌이 반복됨");
    }

    private static String randomCode() {
        char[] code = new char[CODE_LENGTH];
        for (int i = 0; i < CODE_LENGTH; i++) {
            code[i] = CODE_ALPHABET[SECURE_RANDOM.nextInt(CODE_ALPHABET.length)];
        }
        return new String(code);
    }
}
