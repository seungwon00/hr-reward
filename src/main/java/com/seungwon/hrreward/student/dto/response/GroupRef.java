package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.StudentGroup;

// 학생 응답에 붙는 소속 반 (없으면 null)
public record GroupRef(Long groupId, String name) {

    public static GroupRef from(StudentGroup group) {
        return group == null ? null : new GroupRef(group.getId(), group.getName());
    }
}
