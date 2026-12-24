package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.ConsentKind;
import com.seungwon.hrreward.student.domain.ConsentMethod;
import com.seungwon.hrreward.student.domain.StudentConsent;

import java.time.LocalDateTime;

public record ConsentResponse(Long consentId, ConsentKind kind, ConsentMethod method, String consentVersion,
                              String guardianName, String recordedByName, String evidenceNote,
                              LocalDateTime occurredAt) {

    public static ConsentResponse from(StudentConsent consent) {
        return new ConsentResponse(consent.getId(), consent.getKind(), consent.getMethod(),
                consent.getConsentVersion(), consent.guardianDisplayName(),
                consent.getRecordedBy() == null ? null : consent.getRecordedBy().getName(),
                consent.getEvidenceNote(), consent.getOccurredAt());
    }
}
