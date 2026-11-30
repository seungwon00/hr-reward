package com.seungwon.hrreward.store.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class StoreRoleTest {

    @ParameterizedTest
    @CsvSource({
            "OWNER, OWNER, true", "OWNER, MANAGER, true", "OWNER, EMPLOYEE, true",
            "MANAGER, OWNER, false", "MANAGER, MANAGER, true", "MANAGER, EMPLOYEE, true",
            "EMPLOYEE, OWNER, false", "EMPLOYEE, MANAGER, false", "EMPLOYEE, EMPLOYEE, true",
    })
    void higherRoleIncludesLowerRole(StoreRole role, StoreRole required, boolean expected) {
        assertThat(role.isAtLeast(required)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "OWNER, OWNER, false", "OWNER, MANAGER, true", "OWNER, EMPLOYEE, true",
            "MANAGER, OWNER, false", "MANAGER, MANAGER, false", "MANAGER, EMPLOYEE, true",
            "EMPLOYEE, OWNER, false", "EMPLOYEE, MANAGER, false", "EMPLOYEE, EMPLOYEE, false",
    })
    void higherThanIsStrict(StoreRole role, StoreRole other, boolean expected) {
        assertThat(role.isHigherThan(other)).isEqualTo(expected);
    }
}
