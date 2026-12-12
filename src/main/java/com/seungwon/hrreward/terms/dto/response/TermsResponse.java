package com.seungwon.hrreward.terms.dto.response;

import com.seungwon.hrreward.terms.domain.Terms;
import com.seungwon.hrreward.terms.domain.TermsType;

import java.time.LocalDateTime;

public record TermsResponse(TermsType type, String version, String title, boolean required, LocalDateTime effectiveAt) {

    public static TermsResponse from(Terms terms) {
        return new TermsResponse(terms.getType(), terms.getVersion(), terms.getTitle(), terms.isRequired(),
                terms.getEffectiveAt());
    }
}
