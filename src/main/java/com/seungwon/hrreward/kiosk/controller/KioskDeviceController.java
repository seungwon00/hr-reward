package com.seungwon.hrreward.kiosk.controller;

import com.seungwon.hrreward.kiosk.dto.request.KioskDeviceRequest;
import com.seungwon.hrreward.kiosk.dto.response.KioskDeviceResponse;
import com.seungwon.hrreward.kiosk.dto.response.KioskPairingCodeResponse;
import com.seungwon.hrreward.kiosk.service.KioskDeviceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 학원 출석 태블릿 관리 (실장 이상, 학원만). 연결 코드 원문이 담긴 응답은 저장되지 않게 no-store
@RestController
@RequestMapping("/api/v1/stores/{storeId}/kiosk-devices")
@PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
@RequiredArgsConstructor
public class KioskDeviceController {

    private final KioskDeviceService deviceService;

    @PostMapping
    public ResponseEntity<KioskPairingCodeResponse> add(@PathVariable Long storeId, @AuthenticationPrincipal Long userId,
                                                        @Valid @RequestBody KioskDeviceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(deviceService.add(storeId, userId, request));
    }

    @GetMapping
    public List<KioskDeviceResponse> getDevices(@PathVariable Long storeId) {
        return deviceService.getDevices(storeId);
    }

    @PostMapping("/{deviceId}/pairing-code")
    public ResponseEntity<KioskPairingCodeResponse> reissuePairingCode(@PathVariable Long storeId,
                                                                       @PathVariable Long deviceId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(deviceService.reissuePairingCode(storeId, deviceId));
    }

    @PostMapping("/{deviceId}/revoke")
    public KioskDeviceResponse revoke(@PathVariable Long storeId, @PathVariable Long deviceId,
                                      @AuthenticationPrincipal Long userId) {
        return deviceService.revoke(storeId, deviceId, userId);
    }

    @PostMapping("/{deviceId}/unlock")
    public KioskDeviceResponse unlock(@PathVariable Long storeId, @PathVariable Long deviceId) {
        return deviceService.unlock(storeId, deviceId);
    }
}
