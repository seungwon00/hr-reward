package com.seungwon.hrreward.payroll.service;

import com.seungwon.hrreward.payroll.domain.MemberPayProfile;
import com.seungwon.hrreward.payroll.domain.StorePaySettings;
import com.seungwon.hrreward.payroll.dto.request.PayProfileRequest;
import com.seungwon.hrreward.payroll.dto.request.PaySettingsRequest;
import com.seungwon.hrreward.payroll.dto.response.PayProfileResponse;
import com.seungwon.hrreward.payroll.dto.response.PaySettingsResponse;
import com.seungwon.hrreward.payroll.repository.MemberPayProfileRepository;
import com.seungwon.hrreward.payroll.repository.StorePaySettingsRepository;
import com.seungwon.hrreward.store.service.StoreMemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** 매장 급여 설정(5인 이상 여부·직원 공개)과 직원 급여 설정(공제 방식·주휴일). 행이 없으면 기본값 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PaySettingsService {

    private final StorePaySettingsRepository settingsRepository;
    private final MemberPayProfileRepository profileRepository;
    private final StoreMemberService storeMemberService;

    public PaySettingsResponse getSettings(Long storeId) {
        return PaySettingsResponse.from(findSettings(storeId));
    }

    @Transactional
    public PaySettingsResponse changeSettings(Long storeId, PaySettingsRequest request) {
        StorePaySettings settings = settingsRepository.findById(storeId)
                .orElseGet(() -> settingsRepository.save(StorePaySettings.defaults(storeId)));
        settings.change(request.workforceSize(), request.payrollVisibleToEmployees(), request.payDay(),
                request.payMonthOffset());
        return PaySettingsResponse.from(settings);
    }

    StorePaySettings findSettings(Long storeId) {
        return settingsRepository.findById(storeId).orElseGet(() -> StorePaySettings.defaults(storeId));
    }

    // 다른 매장 직원이면 404 (StoreMemberService 규칙)
    public PayProfileResponse getProfile(Long storeId, Long memberId) {
        storeMemberService.getMember(storeId, memberId);
        return PayProfileResponse.from(findProfile(memberId));
    }

    @Transactional
    public PayProfileResponse changeProfile(Long storeId, Long memberId, PayProfileRequest request) {
        storeMemberService.getMember(storeId, memberId);
        MemberPayProfile profile = profileRepository.findById(memberId)
                .orElseGet(() -> profileRepository.save(MemberPayProfile.defaults(memberId)));
        profile.change(request.deductionType(), request.weeklyHoliday());
        return PayProfileResponse.from(profile);
    }

    MemberPayProfile findProfile(Long memberId) {
        return profileRepository.findById(memberId).orElseGet(() -> MemberPayProfile.defaults(memberId));
    }

    /** 직원 id → 설정 (행이 없으면 기본값) */
    Map<Long, MemberPayProfile> findProfiles(Collection<Long> memberIds) {
        Map<Long, MemberPayProfile> saved = profileRepository.findAllById(memberIds).stream()
                .collect(Collectors.toMap(MemberPayProfile::getStoreMemberId, Function.identity()));
        return memberIds.stream().collect(Collectors.toMap(Function.identity(),
                id -> saved.getOrDefault(id, MemberPayProfile.defaults(id)), (a, b) -> a));
    }
}
