package com.seungwon.hrreward.student.controller;

import com.seungwon.hrreward.student.dto.request.ClassRequest;
import com.seungwon.hrreward.student.dto.request.ClassScheduleRequest;
import com.seungwon.hrreward.student.dto.request.EnrollmentRequest;
import com.seungwon.hrreward.student.dto.response.ClassResponse;
import com.seungwon.hrreward.student.service.ClassroomService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// 반·시간표·수강 (MANAGER 이상, 학원만). 강사는 /mine (담당 반 조회)만
@RestController
@RequestMapping("/api/v1/stores/{storeId}/classes")
@RequiredArgsConstructor
public class AcademyClassController {

    private final ClassroomService classroomService;

    @GetMapping
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public List<ClassResponse> getClasses(@PathVariable Long storeId,
                                          @RequestParam(defaultValue = "false") boolean includeInactive) {
        return classroomService.getClasses(storeId, includeInactive);
    }

    @GetMapping("/mine")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'EMPLOYEE')")
    public List<ClassResponse> getMyClasses(@PathVariable Long storeId, @AuthenticationPrincipal Long userId) {
        return classroomService.getMyClasses(storeId, userId);
    }

    @GetMapping("/{classId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ClassResponse getClass(@PathVariable Long storeId, @PathVariable Long classId) {
        return classroomService.getClass(storeId, classId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ClassResponse create(@PathVariable Long storeId, @Valid @RequestBody ClassRequest request) {
        return classroomService.create(storeId, request);
    }

    @PutMapping("/{classId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ClassResponse update(@PathVariable Long storeId, @PathVariable Long classId,
                                @Valid @RequestBody ClassRequest request) {
        return classroomService.update(storeId, classId, request);
    }

    @PostMapping("/{classId}/deactivate")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ClassResponse deactivate(@PathVariable Long storeId, @PathVariable Long classId) {
        return classroomService.deactivate(storeId, classId);
    }

    @PostMapping("/{classId}/activate")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ClassResponse activate(@PathVariable Long storeId, @PathVariable Long classId) {
        return classroomService.activate(storeId, classId);
    }

    @PutMapping("/{classId}/schedules")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ClassResponse replaceSchedules(@PathVariable Long storeId, @PathVariable Long classId,
                                          @Valid @RequestBody ClassScheduleRequest request) {
        return classroomService.replaceSchedules(storeId, classId, request);
    }

    @PostMapping("/{classId}/enrollments")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ClassResponse enroll(@PathVariable Long storeId, @PathVariable Long classId,
                                @Valid @RequestBody EnrollmentRequest request) {
        return classroomService.enroll(storeId, classId, request);
    }

    @DeleteMapping("/{classId}/enrollments/{studentId}")
    @PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
    public ClassResponse unenroll(@PathVariable Long storeId, @PathVariable Long classId,
                                  @PathVariable Long studentId) {
        return classroomService.unenroll(storeId, classId, studentId);
    }
}
