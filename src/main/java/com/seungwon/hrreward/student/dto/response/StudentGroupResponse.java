package com.seungwon.hrreward.student.dto.response;

import com.seungwon.hrreward.student.domain.StudentGroup;

/**
 * 소속 반 한 개 (원장·실장 화면)
 * @param studentCount 이 반에 속한 학생 수 (닫기 확인 다이얼로그에 쓴다)
 */
public record StudentGroupResponse(Long groupId, String name, int sortOrder, long studentCount) {

    public static StudentGroupResponse of(StudentGroup group, long studentCount) {
        return new StudentGroupResponse(group.getId(), group.getName(), group.getSortOrder(), studentCount);
    }
}
