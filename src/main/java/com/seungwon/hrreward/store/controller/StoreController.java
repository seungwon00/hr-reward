package com.seungwon.hrreward.store.controller;

import com.seungwon.hrreward.store.dto.request.AttendanceSettingsRequest;
import com.seungwon.hrreward.store.dto.request.StoreCreateRequest;
import com.seungwon.hrreward.store.dto.request.StoreJoinRequest;
import com.seungwon.hrreward.store.dto.response.AttendanceSettingsResponse;
import com.seungwon.hrreward.store.dto.response.MyStoreResponse;
import com.seungwon.hrreward.store.dto.response.StoreCreateResponse;
import com.seungwon.hrreward.store.dto.response.StoreJoinResponse;
import com.seungwon.hrreward.store.service.StoreMemberService;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.global.web.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class StoreController {

    private final StoreService storeService;
    private final StoreMemberService storeMemberService;
    private final ClientIpResolver clientIpResolver;

    @PostMapping("/stores")
    @ResponseStatus(HttpStatus.CREATED)
    public StoreCreateResponse create(@AuthenticationPrincipal Long userId,
                                      @Valid @RequestBody StoreCreateRequest request) {
        return storeService.create(userId, request);
    }

    @GetMapping("/me/stores")
    public List<MyStoreResponse> getMyStores(@AuthenticationPrincipal Long userId) {
        return storeService.getMyStores(userId);
    }

    @PostMapping("/stores/join")
    @ResponseStatus(HttpStatus.CREATED)
    public StoreJoinResponse join(@AuthenticationPrincipal Long userId, @Valid @RequestBody StoreJoinRequest request,
                                  HttpServletRequest httpRequest) {
        return storeMemberService.join(userId, request.code(), clientIpResolver.resolve(httpRequest));
    }

    @PostMapping("/stores/{storeId}/leave")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public void leave(@PathVariable Long storeId, @AuthenticationPrincipal Long userId) {
        storeMemberService.leave(storeId, userId);
    }

    @GetMapping("/stores/{storeId}/attendance-settings")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public AttendanceSettingsResponse getAttendanceSettings(@PathVariable Long storeId) {
        return storeService.getAttendanceSettings(storeId);
    }

    @PatchMapping("/stores/{storeId}/attendance-settings")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'OWNER')")
    public AttendanceSettingsResponse changeAttendanceSettings(@PathVariable Long storeId,
                                                               @Valid @RequestBody AttendanceSettingsRequest request) {
        return storeService.changeAttendanceSettings(storeId, request);
    }
}
