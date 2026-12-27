package com.seungwon.hrreward.guardian.controller;

import com.seungwon.hrreward.global.web.ClientIpResolver;
import com.seungwon.hrreward.guardian.dto.request.GuardianConsentRequest;
import com.seungwon.hrreward.guardian.dto.request.LinkRequest;
import com.seungwon.hrreward.guardian.dto.response.ChildAttendanceResponse;
import com.seungwon.hrreward.guardian.dto.response.ChildConsentFormResponse;
import com.seungwon.hrreward.guardian.dto.response.ChildCouponResponse;
import com.seungwon.hrreward.guardian.dto.response.ChildPointsResponse;
import com.seungwon.hrreward.guardian.dto.response.GuardianChildResponse;
import com.seungwon.hrreward.guardian.dto.response.GuardianFeedResponse;
import com.seungwon.hrreward.guardian.service.GuardianChildService;
import com.seungwon.hrreward.guardian.service.GuardianFeedService;
import com.seungwon.hrreward.guardian.service.GuardianLinkService;
import com.seungwon.hrreward.studentattendance.dto.request.AttendanceNoticeRequest;
import com.seungwon.hrreward.studentattendance.dto.response.AttendanceNoticeResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;

// 학부모 (설계 6.4). 매장 소속(@storeAuth)이 아니라 자녀 연결로만 권한을 준다: 확인은 서비스(GuardianAuthService, 실패 404).
// 이메일 인증 전이면 다른 API처럼 403 A008 (SecurityConfig)
@RestController
@RequestMapping("/api/v1/guardian")
@RequiredArgsConstructor
public class GuardianController {

    private final GuardianLinkService linkService;
    private final GuardianChildService childService;
    private final GuardianFeedService feedService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/links")
    @ResponseStatus(HttpStatus.CREATED)
    public GuardianChildResponse link(@AuthenticationPrincipal Long userId, @Valid @RequestBody LinkRequest request,
                                      HttpServletRequest httpRequest) {
        Long studentId = linkService.link(userId, request.code(), clientIpResolver.resolve(httpRequest));
        return childService.getChild(userId, studentId);
    }

    @GetMapping("/children")
    public List<GuardianChildResponse> getChildren(@AuthenticationPrincipal Long userId) {
        return childService.getChildren(userId);
    }

    @GetMapping("/children/{studentId}/attendance")
    public ChildAttendanceResponse getAttendance(@AuthenticationPrincipal Long userId, @PathVariable Long studentId,
                                                 @RequestParam(required = false) YearMonth month) {
        return childService.getAttendance(userId, studentId, month);
    }

    @GetMapping("/children/{studentId}/points")
    public ChildPointsResponse getPoints(@AuthenticationPrincipal Long userId, @PathVariable Long studentId) {
        return childService.getPoints(userId, studentId);
    }

    @GetMapping("/children/{studentId}/coupons")
    public List<ChildCouponResponse> getCoupons(@AuthenticationPrincipal Long userId, @PathVariable Long studentId) {
        return childService.getCoupons(userId, studentId);
    }

    @GetMapping("/children/{studentId}/consent-form")
    public ChildConsentFormResponse getConsentForm(@AuthenticationPrincipal Long userId,
                                                   @PathVariable Long studentId) {
        return childService.getConsentForm(userId, studentId);
    }

    @PostMapping("/children/{studentId}/consents")
    public ChildConsentFormResponse grantConsent(@AuthenticationPrincipal Long userId, @PathVariable Long studentId,
                                                 @Valid @RequestBody GuardianConsentRequest request) {
        return childService.grantConsent(userId, studentId, request.consentVersion());
    }

    @PostMapping("/children/{studentId}/consents/withdraw")
    public GuardianChildResponse withdrawConsent(@AuthenticationPrincipal Long userId, @PathVariable Long studentId) {
        return childService.withdrawConsent(userId, studentId);
    }

    @GetMapping("/children/{studentId}/attendance-notices")
    public List<AttendanceNoticeResponse> getNotices(@AuthenticationPrincipal Long userId, @PathVariable Long studentId) {
        return childService.getNotices(userId, studentId);
    }

    @PostMapping("/children/{studentId}/attendance-notices")
    @ResponseStatus(HttpStatus.CREATED)
    public AttendanceNoticeResponse sendNotice(@AuthenticationPrincipal Long userId, @PathVariable Long studentId,
                                               @Valid @RequestBody AttendanceNoticeRequest request) {
        return childService.sendNotice(userId, studentId, request.type(), request.date());
    }

    @PostMapping("/children/{studentId}/attendance-notices/{noticeId}/cancel")
    public AttendanceNoticeResponse cancelNotice(@AuthenticationPrincipal Long userId, @PathVariable Long studentId,
                                                 @PathVariable Long noticeId) {
        return childService.cancelNotice(userId, studentId, noticeId);
    }

    @DeleteMapping("/children/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@AuthenticationPrincipal Long userId, @PathVariable Long studentId) {
        linkService.unlink(userId, studentId);
    }

    @GetMapping("/feed")
    public GuardianFeedResponse getFeed(@AuthenticationPrincipal Long userId,
                                        @RequestParam(required = false) String cursor) {
        return feedService.getFeed(userId, cursor);
    }

    @PostMapping("/feed/seen")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markSeen(@AuthenticationPrincipal Long userId) {
        feedService.markSeen(userId);
    }
}
