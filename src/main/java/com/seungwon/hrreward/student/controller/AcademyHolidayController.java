package com.seungwon.hrreward.student.controller;

import com.seungwon.hrreward.student.dto.request.AcademyHolidayRequest;
import com.seungwon.hrreward.student.dto.response.AcademyHolidayResponse;
import com.seungwon.hrreward.student.service.AcademyHolidayService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

// 휴원·휴강 (MANAGER 이상, 학원만)
@RestController
@RequestMapping("/api/v1/stores/{storeId}/academy-holidays")
@PreAuthorize("@storeAuth.hasRole(#storeId, 'MANAGER')")
@RequiredArgsConstructor
public class AcademyHolidayController {

    private final AcademyHolidayService holidayService;

    @GetMapping
    public List<AcademyHolidayResponse> getHolidays(@PathVariable Long storeId,
                                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return holidayService.getHolidays(storeId, from, to);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AcademyHolidayResponse create(@PathVariable Long storeId, @Valid @RequestBody AcademyHolidayRequest request) {
        return holidayService.create(storeId, request);
    }

    @DeleteMapping("/{holidayId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long storeId, @PathVariable Long holidayId) {
        holidayService.delete(storeId, holidayId);
    }
}
