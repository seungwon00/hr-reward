package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.AcademyClass;

public record ClassRef(Long classId, String name) {

    public static ClassRef from(AcademyClass academyClass) {
        return new ClassRef(academyClass.getId(), academyClass.getName());
    }
}
