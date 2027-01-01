package com.seungwon.hrreward.studentaccount.controller;

import com.seungwon.hrreward.global.auth.RefreshTokenCookies;
import com.seungwon.hrreward.guardian.dto.response.ChildAttendanceResponse;
import com.seungwon.hrreward.guardian.dto.response.ChildCouponResponse;
import com.seungwon.hrreward.guardian.dto.response.ChildPointsResponse;
import com.seungwon.hrreward.studentaccount.dto.request.StudentAccountDeleteRequest;
import com.seungwon.hrreward.studentaccount.dto.request.StudentPasswordChangeRequest;
import com.seungwon.hrreward.studentaccount.dto.response.StudentMeResponse;
import com.seungwon.hrreward.studentaccount.service.StudentAccountService;
import com.seungwon.hrreward.studentaccount.service.StudentSelfService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;

// 학생 본인 (설계 6.6). 학생 계정(ROLE_CHILD)만 닿는다 (SecurityConfig). 조회 본문은 보호자의 자녀 정보와 같다.
// 비밀번호 변경·계정 삭제는 학생 본인이 만든 계정(SELF)만(L004). 성공하면 모든 기기에서 로그아웃되고
// 이 기기의 리프레시 쿠키도 로그아웃 API와 같이 만료시킨다 (웹은 다시 로그인)
@RestController
@RequestMapping("/api/v1/me/student")
@RequiredArgsConstructor
public class StudentMeController {

    private final StudentSelfService selfService;
    private final StudentAccountService accountService;
    private final RefreshTokenCookies refreshTokenCookies;

    @GetMapping
    public StudentMeResponse getMe(@AuthenticationPrincipal Long userId) {
        return selfService.getMe(userId);
    }

    @GetMapping("/attendance")
    public ChildAttendanceResponse getAttendance(@AuthenticationPrincipal Long userId,
                                                 @RequestParam(required = false) YearMonth month) {
        return selfService.getAttendance(userId, month);
    }

    @GetMapping("/points")
    public ChildPointsResponse getPoints(@AuthenticationPrincipal Long userId) {
        return selfService.getPoints(userId);
    }

    @GetMapping("/coupons")
    public List<ChildCouponResponse> getCoupons(@AuthenticationPrincipal Long userId) {
        return selfService.getCoupons(userId);
    }

    @PostMapping("/password")
    public ResponseEntity<Void> changePassword(@AuthenticationPrincipal Long userId,
                                               @Valid @RequestBody StudentPasswordChangeRequest request) {
        accountService.changePasswordBySelf(userId, request.currentPassword(), request.newPassword());
        return loggedOut();
    }

    @DeleteMapping("/account")
    public ResponseEntity<Void> deleteAccount(@AuthenticationPrincipal Long userId,
                                              @Valid @RequestBody StudentAccountDeleteRequest request) {
        accountService.deleteBySelf(userId, request.password());
        return loggedOut();
    }

    private ResponseEntity<Void> loggedOut() {
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookies.expire().toString())
                .build();
    }
}
