package com.seungwon.hrreward.student.dto.response;

/**
 * 등록·재발급 직후 한 번만 내려 주는 PIN 원문. 서버는 원문을 저장하지 않아 다시 볼 수 없다
 */
public record StudentPinResponse(StudentResponse student, String pin) {
}
