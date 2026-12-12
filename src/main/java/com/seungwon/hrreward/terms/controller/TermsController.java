package com.seungwon.hrreward.terms.controller;

import com.seungwon.hrreward.terms.dto.response.TermsResponse;
import com.seungwon.hrreward.terms.service.TermsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/terms")
@RequiredArgsConstructor
public class TermsController {

    private final TermsService termsService;

    // 현재 시행 중인 약관 목록 (가입 화면). 로그인 없이 호출
    @GetMapping
    public List<TermsResponse> getCurrentTerms() {
        return termsService.getCurrentTerms();
    }
}
