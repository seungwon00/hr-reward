package com.seungwon.hrreward.store.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "stores")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Store extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    // 만들 때 정하고 바꾸지 않는다 (변경 메서드 없음)
    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 20, updatable = false)
    private StoreType type;

    // 하이픈 없는 숫자 10자리. 진위 확인 전이라 유니크 아님 (V2)
    @Column(name = "business_number", length = 10)
    private String businessNumber;

    @Column(name = "address", length = 255)
    private String address;

    @Column(name = "phone", length = 20)
    private String phone;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private StoreStatus status;

    // 출근이 일정 시작 + 이 값(분)보다 늦으면 지각
    @Column(name = "late_grace_minutes", nullable = false)
    private int lateGraceMinutes = DEFAULT_GRACE_MINUTES;

    // 퇴근이 일정 종료 - 이 값(분)보다 이르면 조퇴
    @Column(name = "early_leave_grace_minutes", nullable = false)
    private int earlyLeaveGraceMinutes = DEFAULT_GRACE_MINUTES;

    // 직원이 자기 출퇴근 기록을 고칠 때 바로 반영할지, 승인을 받을지
    @Enumerated(EnumType.STRING)
    @Column(name = "attendance_correction_mode", nullable = false, length = 20)
    private AttendanceCorrectionMode attendanceCorrectionMode = AttendanceCorrectionMode.IMMEDIATE;

    public static final int DEFAULT_GRACE_MINUTES = 5;
    public static final int MAX_GRACE_MINUTES = 60;

    private Store(String name, StoreType type, String businessNumber, String address, String phone) {
        this.name = name;
        this.type = type;
        this.businessNumber = businessNumber;
        this.address = address;
        this.phone = phone;
        this.status = StoreStatus.ACTIVE;
    }

    public static Store create(String name, String businessNumber, String address, String phone) {
        return create(name, StoreType.STORE, businessNumber, address, phone);
    }

    public static Store create(String name, StoreType type, String businessNumber, String address, String phone) {
        return new Store(name, type, businessNumber, address, phone);
    }

    public void changeAttendanceGrace(int lateGraceMinutes, int earlyLeaveGraceMinutes) {
        if (!isValidGrace(lateGraceMinutes) || !isValidGrace(earlyLeaveGraceMinutes)) {
            throw new BusinessException(ErrorCode.INVALID_INPUT, "허용 시간은 0~" + MAX_GRACE_MINUTES + "분이어야 합니다.");
        }
        this.lateGraceMinutes = lateGraceMinutes;
        this.earlyLeaveGraceMinutes = earlyLeaveGraceMinutes;
    }

    // 바꿔도 이미 들어온 대기 요청은 그대로 승인·거절·취소할 수 있다
    public void changeAttendanceCorrectionMode(AttendanceCorrectionMode mode) {
        this.attendanceCorrectionMode = mode;
    }

    private static boolean isValidGrace(int minutes) {
        return minutes >= 0 && minutes <= MAX_GRACE_MINUTES;
    }

    public void close() {
        if (status == StoreStatus.CLOSED) {
            throw new BusinessException(ErrorCode.STORE_ALREADY_CLOSED);
        }
        this.status = StoreStatus.CLOSED;
    }
}
