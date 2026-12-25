package com.seungwon.hrreward.student.service;

import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.AcademySettings;
import com.seungwon.hrreward.student.domain.ConsentForm;
import com.seungwon.hrreward.student.domain.StudentStatus;
import com.seungwon.hrreward.student.dto.request.AcademySettingsRequest;
import com.seungwon.hrreward.student.dto.response.AcademySettingsResponse;
import com.seungwon.hrreward.student.dto.response.ConsentFormResponse;
import com.seungwon.hrreward.student.repository.AcademySettingsRepository;
import com.seungwon.hrreward.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AcademySettingsService {

    private final AcademySettingsRepository settingsRepository;
    private final StudentRepository studentRepository;
    private final StoreService storeService;

    public AcademySettingsResponse getSettings(Long storeId) {
        storeService.requireAcademy(storeId);
        return toResponse(storeId, getOrDefault(storeId));
    }

    @Transactional
    public AcademySettingsResponse change(Long storeId, AcademySettingsRequest request) {
        storeService.requireAcademy(storeId);
        AcademySettings settings = getOrDefault(storeId);
        settings.change(request.studentLateGraceMinutes(), request.studentEarlyLeaveGraceMinutes(),
                request.pinLength(), request.kioskShowPoints(), request.retentionDaysAfterLeave());
        return toResponse(storeId, settingsRepository.save(settings));
    }

    // 인쇄용 동의서: 학원 이름, 문안 버전, 퇴원 후 보유 기간, 앱 철회 유예
    public ConsentFormResponse getConsentForm(Long storeId) {
        Store store = storeService.requireAcademy(storeId);
        return new ConsentFormResponse(store.getName(), ConsentForm.CURRENT_VERSION,
                getOrDefault(storeId).getRetentionDaysAfterLeave(), StudentService.APP_WITHDRAWAL_GRACE_DAYS);
    }

    // 행이 없으면 저장하지 않은 기본값. 출석 판정(지각·조퇴 허용)·태블릿(PIN 길이)도 쓴다
    public AcademySettings getOrDefault(Long storeId) {
        return settingsRepository.findById(storeId).orElseGet(() -> AcademySettings.defaults(storeId));
    }

    private AcademySettingsResponse toResponse(Long storeId, AcademySettings settings) {
        return AcademySettingsResponse.of(settings,
                studentRepository.countByStoreIdAndStatus(storeId, StudentStatus.ACTIVE));
    }
}
