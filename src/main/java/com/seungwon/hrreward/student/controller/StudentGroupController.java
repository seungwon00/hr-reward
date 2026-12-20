package com.seungwon.hrreward.student.controller;

import com.seungwon.hrreward.student.dto.request.StudentGroupOrderRequest;
import com.seungwon.hrreward.student.dto.request.StudentGroupRequest;
import com.seungwon.hrreward.student.dto.response.StudentGroupResponse;
import com.seungwon.hrreward.student.service.StudentGroupService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 소속 반 관리 (MANAGER 이상, 학원만). 수업 반(/classes)과 별개
@RestController
@RequestMapping("/api/v1/stores/{storeId}/student-groups")
@PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
@RequiredArgsConstructor
public class StudentGroupController {

    private final StudentGroupService groupService;

    @GetMapping
    public List<StudentGroupResponse> getGroups(@PathVariable Long storeId) {
        return groupService.getGroups(storeId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StudentGroupResponse create(@PathVariable Long storeId, @Valid @RequestBody StudentGroupRequest request) {
        return groupService.create(storeId, request);
    }

    @PatchMapping("/{groupId}")
    public StudentGroupResponse rename(@PathVariable Long storeId, @PathVariable Long groupId,
                                       @Valid @RequestBody StudentGroupRequest request) {
        return groupService.rename(storeId, groupId, request);
    }

    @PutMapping("/order")
    public List<StudentGroupResponse> reorder(@PathVariable Long storeId,
                                              @Valid @RequestBody StudentGroupOrderRequest request) {
        return groupService.reorder(storeId, request);
    }

    @PostMapping("/{groupId}/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void close(@PathVariable Long storeId, @PathVariable Long groupId) {
        groupService.close(storeId, groupId);
    }
}
