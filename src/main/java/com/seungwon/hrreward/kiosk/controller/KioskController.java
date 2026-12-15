package com.seungwon.hrreward.kiosk.controller;

import com.seungwon.hrreward.global.auth.KioskCookies;
import com.seungwon.hrreward.global.auth.KioskPrincipal;
import com.seungwon.hrreward.global.web.ClientIpResolver;
import com.seungwon.hrreward.kiosk.dto.request.KioskConfirmRequest;
import com.seungwon.hrreward.kiosk.dto.request.KioskPairRequest;
import com.seungwon.hrreward.kiosk.dto.request.KioskPinRequest;
import com.seungwon.hrreward.kiosk.dto.response.KioskLookupResponse;
import com.seungwon.hrreward.kiosk.dto.response.KioskMeResponse;
import com.seungwon.hrreward.kiosk.service.KioskAttendanceService;
import com.seungwon.hrreward.kiosk.service.KioskDeviceService;
import com.seungwon.hrreward.studentattendance.dto.response.VisitResultResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 학원 출석 태블릿 API. 연결(pair)만 공개이고 나머지는 태블릿 자격 쿠키(ROLE_KIOSK)로만 닿는다 (SecurityConfig).
 * 학생 이름이 담긴 응답은 저장되지 않게 no-store
 */
@RestController
@RequestMapping(KioskCookies.PATH)
@RequiredArgsConstructor
public class KioskController {

    private final KioskDeviceService deviceService;
    private final KioskAttendanceService attendanceService;
    private final KioskCookies kioskCookies;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/pair")
    public ResponseEntity<KioskMeResponse> pair(@Valid @RequestBody KioskPairRequest request,
                                                HttpServletRequest httpRequest) {
        KioskDeviceService.Paired paired = deviceService.pair(request.code(), clientIpResolver.resolve(httpRequest));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, kioskCookies.issue(paired.token()).toString())
                .cacheControl(CacheControl.noStore())
                .body(paired.me());
    }

    @GetMapping("/me")
    public KioskMeResponse me(@AuthenticationPrincipal KioskPrincipal device) {
        return deviceService.getMe(device);
    }

    @PostMapping("/lookup")
    public ResponseEntity<KioskLookupResponse> lookup(@AuthenticationPrincipal KioskPrincipal device,
                                                      @Valid @RequestBody KioskPinRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(attendanceService.lookup(device, request.pin()));
    }

    @PostMapping("/confirm")
    public ResponseEntity<VisitResultResponse> confirm(@AuthenticationPrincipal KioskPrincipal device,
                                                       @Valid @RequestBody KioskConfirmRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(attendanceService.confirm(device, request.confirmId()));
    }

    @PostMapping("/cancel")
    public ResponseEntity<Void> cancel(@AuthenticationPrincipal KioskPrincipal device,
                                       @Valid @RequestBody KioskConfirmRequest request) {
        attendanceService.cancel(device, request.confirmId());
        return ResponseEntity.noContent().build();
    }
}
