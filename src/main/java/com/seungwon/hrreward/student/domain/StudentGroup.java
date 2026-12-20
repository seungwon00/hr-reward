package com.seungwon.hrreward.student.domain;

import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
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

import java.time.LocalDateTime;

/**
 * 소속 반: 수업 반(AcademyClass)과 별개인 학원 안의 묶음(초등부·중등부 등). 학생은 0~1개에 속한다.
 * 지우지 않고 닫는다 (설계 academy.md 15.3)
 */
@Getter
@Entity
@Table(name = "student_groups")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StudentGroup extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_id", nullable = false, updatable = false)
    private Store store;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    // 열린 반끼리 이름 중복 금지용 생성 컬럼 (DB가 계산)
    @Column(name = "open_name", length = 50, insertable = false, updatable = false)
    private String openName;

    private StudentGroup(Store store, String name, int sortOrder) {
        this.store = store;
        this.sortOrder = sortOrder;
        rename(name);
    }

    public static StudentGroup create(Store store, String name, int sortOrder) {
        return new StudentGroup(store, name, sortOrder);
    }

    public void rename(String name) {
        requireOpen();
        this.name = name.strip();
    }

    public void moveTo(int sortOrder) {
        requireOpen();
        this.sortOrder = sortOrder;
    }

    public void close(LocalDateTime now) {
        requireOpen();
        this.closedAt = now;
    }

    public boolean isOpen() {
        return closedAt == null;
    }

    public void requireOpen() {
        if (!isOpen()) {
            throw new BusinessException(ErrorCode.STUDENT_GROUP_CLOSED);
        }
    }
}
