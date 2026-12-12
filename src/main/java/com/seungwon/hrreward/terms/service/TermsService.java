package com.seungwon.hrreward.terms.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.terms.domain.Terms;
import com.seungwon.hrreward.terms.domain.TermsType;
import com.seungwon.hrreward.terms.domain.UserTermsAgreement;
import com.seungwon.hrreward.terms.dto.request.TermsAgreementRequest;
import com.seungwon.hrreward.terms.dto.response.TermsResponse;
import com.seungwon.hrreward.terms.repository.TermsRepository;
import com.seungwon.hrreward.terms.repository.UserTermsAgreementRepository;
import com.seungwon.hrreward.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class TermsService {

    private static final Comparator<Terms> BY_TYPE = Comparator.comparing(Terms::getType);

    private final TermsRepository termsRepository;
    private final UserTermsAgreementRepository agreementRepository;
    private final UserService userService;
    private final Clock clock;

    // 화면 표시 순서는 TermsType 선언 순서 (이용약관 → 개인정보)
    public List<TermsResponse> getCurrentTerms() {
        return termsRepository.findCurrent(LocalDateTime.now(clock)).stream()
                .sorted(BY_TYPE)
                .map(TermsResponse::from)
                .toList();
    }

    /**
     * 가입할 때 동의한 약관을 기록한다 (가입과 같은 트랜잭션).
     * 현재 필수 약관마다 같은 type이 있어야 하고(없으면 A009), version도 같아야 한다
     * (다르면 A010: 가입 화면을 열어 둔 사이 약관이 개정됨 → 웹은 약관을 다시 불러온다).
     * 선택 약관은 현재 버전에 동의했을 때만 기록한다
     */
    @Transactional
    public void recordSignUpAgreements(Long userId, List<TermsAgreementRequest> agreedTerms) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Terms> current = termsRepository.findCurrent(now);
        Map<TermsType, String> agreedVersions = agreedTerms.stream()
                .collect(Collectors.toMap(TermsAgreementRequest::type, TermsAgreementRequest::version,
                        (first, second) -> first));

        List<Terms> required = current.stream().filter(Terms::isRequired).toList();
        if (required.stream().anyMatch(terms -> !agreedVersions.containsKey(terms.getType()))) {
            throw new BusinessException(ErrorCode.TERMS_AGREEMENT_REQUIRED);
        }
        if (required.stream().anyMatch(terms -> !terms.getVersion().equals(agreedVersions.get(terms.getType())))) {
            throw new BusinessException(ErrorCode.TERMS_VERSION_OUTDATED);
        }

        List<UserTermsAgreement> agreements = current.stream()
                .filter(terms -> terms.getVersion().equals(agreedVersions.get(terms.getType())))
                .map(terms -> UserTermsAgreement.agree(userService.getReference(userId), terms, now))
                .toList();
        agreementRepository.saveAll(agreements);
    }

    // 재동의가 필요한 약관 (현재 필수 약관 중 동의 행이 없는 것). 재동의 API·화면은 첫 약관 개정 때
    public List<TermsResponse> getMissingRequiredTerms(Long userId) {
        return agreementRepository.findMissingRequired(userId, LocalDateTime.now(clock)).stream()
                .sorted(BY_TYPE)
                .map(TermsResponse::from)
                .toList();
    }
}
