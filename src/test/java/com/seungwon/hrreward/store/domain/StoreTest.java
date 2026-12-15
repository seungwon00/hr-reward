package com.seungwon.hrreward.store.domain;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StoreTest {

    private final Store store = Store.create("테스트 매장", null, null, null);

    @Test
    void createdStoreIsActive() {
        assertThat(store.getStatus()).isEqualTo(StoreStatus.ACTIVE);
    }

    @Test
    void typeDefaultsToStore() {
        assertThat(store.getType()).isEqualTo(StoreType.STORE);
    }

    @Test
    void academyTypeIsKept() {
        Store academy = Store.create("수학학원", StoreType.ACADEMY, null, null, null);

        assertThat(academy.getType()).isEqualTo(StoreType.ACADEMY);
    }

    @Test
    void closeChangesStatus() {
        store.close();

        assertThat(store.getStatus()).isEqualTo(StoreStatus.CLOSED);
    }

    @Test
    void closedStoreCannotBeClosedAgain() {
        store.close();

        assertThatThrownBy(store::close)
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.STORE_ALREADY_CLOSED);
    }

    @Test
    void attendanceGraceDefaultsToFiveMinutes() {
        assertThat(store.getLateGraceMinutes()).isEqualTo(5);
        assertThat(store.getEarlyLeaveGraceMinutes()).isEqualTo(5);
    }

    @Test
    void attendanceGraceIsBetweenZeroAndSixty() {
        store.changeAttendanceGrace(0, 60);

        assertThat(store.getLateGraceMinutes()).isZero();
        assertThat(store.getEarlyLeaveGraceMinutes()).isEqualTo(60);
        assertThatThrownBy(() -> store.changeAttendanceGrace(61, 5))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INVALID_INPUT);
        assertThatThrownBy(() -> store.changeAttendanceGrace(5, -1))
                .isInstanceOf(BusinessException.class);
        assertThat(store.getLateGraceMinutes()).isZero();
    }
}
