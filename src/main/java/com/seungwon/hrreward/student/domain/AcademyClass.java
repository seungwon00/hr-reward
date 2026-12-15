package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreMember;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 학원의 반 (Java 예약어 class를 피해 AcademyClass). 삭제하지 않고 운영을 멈춘다(active = false)
 */
@Getter
@Entity
@Table(name = "classes")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AcademyClass extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    // 담당 강사. 강사는 담당 반 학생만 본다
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_member_id")
    private StoreMember teacher;

    @Column(name = "active", nullable = false)
    private boolean active;

    // 켜진 반끼리 이름 중복 금지용 생성 컬럼 (DB가 계산)
    @Column(name = "active_name", length = 50, insertable = false, updatable = false)
    private String activeName;

    private AcademyClass(Store store, String name, StoreMember teacher) {
        this.store = store;
        this.active = true;
        change(name, teacher);
    }

    public static AcademyClass create(Store store, String name, StoreMember teacher) {
        return new AcademyClass(store, name, teacher);
    }

    public void change(String name, StoreMember teacher) {
        this.name = name.strip();
        this.teacher = teacher;
    }

    public void deactivate() {
        this.active = false;
    }

    public void activate() {
        this.active = true;
    }

    public void requireActive() {
        if (!active) {
            throw new BusinessException(ErrorCode.CLASS_INACTIVE);
        }
    }

    public boolean isTaughtBy(Long memberId) {
        return teacher != null && teacher.getId().equals(memberId);
    }
}
