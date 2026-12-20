package com.seungwon.hrreward.student.service;

import com.seungwon.hrreward.global.exception.BusinessException;
import com.seungwon.hrreward.global.exception.ErrorCode;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.service.StoreService;
import com.seungwon.hrreward.student.domain.StudentGroup;
import com.seungwon.hrreward.student.dto.request.StudentGroupOrderRequest;
import com.seungwon.hrreward.student.dto.request.StudentGroupRequest;
import com.seungwon.hrreward.student.dto.response.StudentGroupResponse;
import com.seungwon.hrreward.student.repository.StudentGroupRepository;
import com.seungwon.hrreward.student.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 소속 반 관리 (MANAGER 이상, 학원만). 수업 반과 별개인 묶음이다 (설계 academy.md 15.3).
 * 닫으면 소속 학생은 "소속 없음"이 된다
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StudentGroupService {

    private final StudentGroupRepository groupRepository;
    private final StudentRepository studentRepository;
    private final StoreService storeService;
    private final Clock clock;

    /** 열린 소속 반을 화면 순서대로, 반마다 소속 학생 수와 함께 */
    public List<StudentGroupResponse> getGroups(Long storeId) {
        storeService.requireAcademy(storeId);
        Map<Long, Long> counts = studentRepository.countByGroup(storeId).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
        return groupRepository.findOpen(storeId).stream()
                .map(g -> StudentGroupResponse.of(g, counts.getOrDefault(g.getId(), 0L)))
                .toList();
    }

    @Transactional
    public StudentGroupResponse create(Long storeId, StudentGroupRequest request) {
        Store store = storeService.requireAcademy(storeId);
        String name = request.name().strip();
        requireUniqueName(storeId, name);
        StudentGroup group = StudentGroup.create(store, name, groupRepository.maxOpenSortOrder(storeId) + 1);
        saveUnique(group);
        return StudentGroupResponse.of(group, 0);
    }

    @Transactional
    public StudentGroupResponse rename(Long storeId, Long groupId, StudentGroupRequest request) {
        storeService.requireAcademy(storeId);
        StudentGroup group = getGroupOf(storeId, groupId);
        String name = request.name().strip();
        if (!group.getName().equals(name)) {
            requireUniqueName(storeId, name);
        }
        group.rename(name);
        saveUnique(group);
        return StudentGroupResponse.of(group, studentRepository.countByStoreIdAndGroupId(storeId, groupId));
    }

    /** 열린 소속 반 전체를 보낸 순서대로 다시 매긴다. 빠지거나 남는 반이 있으면 거절 */
    @Transactional
    public List<StudentGroupResponse> reorder(Long storeId, StudentGroupOrderRequest request) {
        storeService.requireAcademy(storeId);
        List<StudentGroup> open = groupRepository.findOpen(storeId);
        Map<Long, StudentGroup> byId = open.stream().collect(Collectors.toMap(StudentGroup::getId, g -> g));
        List<Long> ids = request.groupIds();
        if (ids.size() != open.size() || !byId.keySet().equals(new HashSet<>(ids))) {
            throw new BusinessException(ErrorCode.STUDENT_GROUP_NOT_FOUND);
        }
        for (int i = 0; i < ids.size(); i++) {
            byId.get(ids.get(i)).moveTo(i + 1);
        }
        return getGroups(storeId);
    }

    /** 닫기: 소속 학생은 "소속 없음"으로. 화면이 먼저 확인 다이얼로그로 학생 수를 알린다 */
    @Transactional
    public void close(Long storeId, Long groupId) {
        storeService.requireAcademy(storeId);
        StudentGroup group = getGroupOf(storeId, groupId);
        group.close(LocalDateTime.now(clock));
        studentRepository.clearGroup(storeId, groupId);
    }

    /** 학생 등록·수정에서 고른 소속 반. 다른 학원 반이면 404, 닫은 반이면 409 */
    public StudentGroup getOpenGroup(Long storeId, Long groupId) {
        StudentGroup group = getGroupOf(storeId, groupId);
        group.requireOpen();
        return group;
    }

    private void requireUniqueName(Long storeId, String name) {
        if (groupRepository.existsByStoreIdAndNameAndClosedAtIsNull(storeId, name)) {
            throw new BusinessException(ErrorCode.STUDENT_GROUP_NAME_DUPLICATE);
        }
    }

    // 동시에 같은 이름을 만든 경우 DB 유니크(store_id, open_name)가 막는다
    private void saveUnique(StudentGroup group) {
        try {
            groupRepository.saveAndFlush(group);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.STUDENT_GROUP_NAME_DUPLICATE);
        }
    }

    // 다른 학원의 소속 반이면 존재를 드러내지 않도록 404
    private StudentGroup getGroupOf(Long storeId, Long groupId) {
        return groupRepository.findByIdAndStoreId(groupId, storeId)
                .orElseThrow(() -> new BusinessException(ErrorCode.STUDENT_GROUP_NOT_FOUND));
    }
}
