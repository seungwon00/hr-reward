package com.seungwon.hrreward.payroll.controller;

import com.seungwon.hrreward.payroll.dto.response.HolidayYearResponse;
import com.seungwon.hrreward.payroll.service.PublicHolidayService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

// 관공서 공휴일 (매장 무관 공용). 로그인한 사용자면 누구나
@RestController
@RequestMapping("/api/v1/holidays")
@RequiredArgsConstructor
public class HolidayController {

    private final PublicHolidayService holidayService;

    @GetMapping
    public HolidayYearResponse getYear(@RequestParam int year) {
        return holidayService.getYear(year);
    }
}
