package com.seungwon.hrreward.store.domain;

public enum StoreRole {
    OWNER(3), MANAGER(2), EMPLOYEE(1);

    private final int level;

    StoreRole(int level) {
        this.level = level;
    }

    // 상위 역할은 하위 역할의 권한을 포함한다 (OWNER ⊃ MANAGER ⊃ EMPLOYEE)
    public boolean isAtLeast(StoreRole required) {
        return level >= required.level;
    }

    public boolean isHigherThan(StoreRole other) {
        return level > other.level;
    }
}
