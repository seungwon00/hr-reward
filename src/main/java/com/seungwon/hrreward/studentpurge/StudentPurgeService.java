package com.seungwon.hrreward.studentpurge;

import com.seungwon.hrreward.coupon.service.CouponService;
import com.seungwon.hrreward.guardian.service.GuardianLinkService;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.service.StudentService;
import com.seungwon.hrreward.studentattendance.service.AttendanceNoticeService;
import com.seungwon.hrreward.studentattendance.service.SessionMarkService;
import com.seungwon.hrreward.studentattendance.service.StudentClosingService;
import com.seungwon.hrreward.studentaccount.service.StudentAccountService;
import com.seungwon.hrreward.studentattendance.service.StudentVisitService;
import com.seungwon.hrreward.studentpoint.service.StudentPointService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * 학생 1명 파기 (설계 8.4·8.5, 결정 21·23). 학생 1명 = 트랜잭션 1개: 중간에 실패하면 그 학생은 통째로 롤백되고
 * 파기 예정일이 그대로라 다음 실행 때 다시 대상이 된다.
 * FK 때문에 아래 순서로 각 도메인 서비스를 부른다. 이 패키지는 다른 도메인을 부르기만 하고 거꾸로 불리지 않는다(순환 없음).
 * 하위 표는 모두 쿼리로 지우고(영속성 컨텍스트를 flush·clear) 학생 행도 쿼리로 지워서, 메모리에 남은 연관이 다시 flush되지 않는다
 */
@Service
@RequiredArgsConstructor
public class StudentPurgeService {

    private final StudentService studentService;
    private final CouponService couponService;
    private final StudentPointService studentPointService;
    private final StudentClosingService closingService;
    private final SessionMarkService sessionMarkService;
    private final AttendanceNoticeService noticeService;
    private final StudentVisitService visitService;
    private final GuardianLinkService guardianLinkService;
    private final StudentAccountService studentAccountService;
    private final Clock clock;

    /**
     * @return 지웠으면 true. 이미 지워졌거나(다시 돈 배치) 그 사이 되살아나 대상이 아니면 false
     */
    @Transactional
    public boolean purge(Long studentId, LocalDate today) {
        Optional<Student> locked = studentService.lockForPurge(studentId, today);
        if (locked.isEmpty()) {
            return false;
        }
        Long storeId = locked.get().getStore().getId();
        boolean consentWithdrawn = locked.get().isConsentWithdrawn();

        // 0. 학생 계정: 연결 해제 + 익명화, student_account_link_codes, child_account_guardians.
        //    잠근 학생 엔티티가 영속 상태일 때 (아래 쿼리 삭제들이 영속성 컨텍스트를 비우기 전에)
        studentAccountService.deleteAllOfStudent(locked.get());
        couponService.deleteAllOfStudent(studentId);            // 1. coupons (원장 행을 FK로 가리킨다)
        studentPointService.deleteLedgerOfStudent(studentId);   // 2. student_point_ledger
        closingService.deleteSummariesOfStudent(studentId);     // 3. student_closing_summaries
        sessionMarkService.deleteAllOfStudent(studentId);       // 4. student_session_marks
        noticeService.deleteAllOfStudent(studentId);            // 4-1. attendance_notices (보호자 출석 연락)
        visitService.deleteAllOfStudent(studentId);             // 5. student_visits
        studentService.deleteEnrollmentsOf(studentId);          // 6. class_enrollments
        guardianLinkService.deleteAllOfStudent(studentId);      // 7. student_link_codes, guardian_links
        // 8. (철회였다면 익명 기록) student_consents, 9. students
        studentService.purgeConsentsAndStudent(studentId, storeId, consentWithdrawn, LocalDateTime.now(clock));
        return true;
    }
}
