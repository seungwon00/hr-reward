package com.seungwon.hrreward.db;

import com.seungwon.hrreward.TestcontainersConfiguration;
import com.seungwon.hrreward.attendance.domain.AttendanceCorrectionRequest;
import com.seungwon.hrreward.attendance.domain.AttendanceRecord;
import com.seungwon.hrreward.attendance.domain.AttendanceRecordHistory;
import com.seungwon.hrreward.closing.domain.AttendanceClosing;
import com.seungwon.hrreward.closing.domain.AttendanceClosingSummary;
import com.seungwon.hrreward.coupon.domain.Coupon;
import com.seungwon.hrreward.coupon.domain.CouponTemplate;
import com.seungwon.hrreward.global.common.BaseTimeEntity;
import com.seungwon.hrreward.guardian.domain.GuardianLink;
import com.seungwon.hrreward.guardian.domain.StudentLinkCode;
import com.seungwon.hrreward.studentaccount.domain.ChildAccountGuardian;
import com.seungwon.hrreward.studentaccount.domain.StudentAccountLinkCode;
import com.seungwon.hrreward.payroll.domain.HourlyWage;
import com.seungwon.hrreward.payroll.domain.MemberPayProfile;
import com.seungwon.hrreward.payroll.domain.MinimumWage;
import com.seungwon.hrreward.payroll.domain.PayrollStatement;
import com.seungwon.hrreward.payroll.domain.PayrollStatementLine;
import com.seungwon.hrreward.payroll.domain.PublicHoliday;
import com.seungwon.hrreward.payroll.domain.SocialInsuranceRate;
import com.seungwon.hrreward.payroll.domain.StorePaySettings;
import com.seungwon.hrreward.reward.domain.RewardCandidate;
import com.seungwon.hrreward.reward.domain.RewardRule;
import com.seungwon.hrreward.schedule.domain.WorkSchedule;
import com.seungwon.hrreward.shiftswap.domain.ShiftSwapRequest;
import com.seungwon.hrreward.store.domain.Store;
import com.seungwon.hrreward.store.domain.StoreInvitation;
import com.seungwon.hrreward.store.domain.StoreMember;
import com.seungwon.hrreward.student.domain.AcademyClass;
import com.seungwon.hrreward.kiosk.domain.KioskDevice;
import com.seungwon.hrreward.student.domain.AcademyHoliday;
import com.seungwon.hrreward.student.domain.AcademySettings;
import com.seungwon.hrreward.student.domain.ClassEnrollment;
import com.seungwon.hrreward.student.domain.ClassSchedule;
import com.seungwon.hrreward.student.domain.Student;
import com.seungwon.hrreward.student.domain.StudentConsent;
import com.seungwon.hrreward.student.domain.StudentGroup;
import com.seungwon.hrreward.studentattendance.domain.StudentAttendanceClosing;
import com.seungwon.hrreward.studentattendance.domain.StudentClosingSummary;
import com.seungwon.hrreward.studentattendance.domain.StudentSessionMark;
import com.seungwon.hrreward.studentpoint.domain.PointExchangeItem;
import com.seungwon.hrreward.studentpoint.domain.PointLedgerEntry;
import com.seungwon.hrreward.studentpoint.domain.StudentRewardRule;
import com.seungwon.hrreward.studentattendance.domain.StudentVisit;
import com.seungwon.hrreward.terms.domain.Terms;
import com.seungwon.hrreward.terms.domain.UserTermsAgreement;
import com.seungwon.hrreward.user.domain.User;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

// ddl-auto: validate는 컬럼 존재와 타입만 확인하므로,
// 누락된 컬럼과 nullable, 길이, 생성 컬럼 여부까지 information_schema와 비교
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class EntitySchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @ParameterizedTest
    @ValueSource(classes = {User.class, Store.class, StoreMember.class, StoreInvitation.class, WorkSchedule.class,
            AttendanceRecord.class, AttendanceCorrectionRequest.class, AttendanceRecordHistory.class,
            AttendanceClosing.class, AttendanceClosingSummary.class, CouponTemplate.class,
            Coupon.class, RewardRule.class, RewardCandidate.class, Terms.class, UserTermsAgreement.class,
            ShiftSwapRequest.class, MinimumWage.class, PublicHoliday.class, SocialInsuranceRate.class,
            StorePaySettings.class, HourlyWage.class, MemberPayProfile.class, PayrollStatement.class,
            PayrollStatementLine.class, AcademySettings.class, Student.class, StudentGroup.class, StudentConsent.class,
            AcademyClass.class, ClassSchedule.class, ClassEnrollment.class, AcademyHoliday.class,
            KioskDevice.class, StudentVisit.class, StudentSessionMark.class,
            StudentRewardRule.class, PointLedgerEntry.class, PointExchangeItem.class, StudentAttendanceClosing.class,
            StudentClosingSummary.class, GuardianLink.class, StudentLinkCode.class, ChildAccountGuardian.class,
            StudentAccountLinkCode.class})
    void entityColumnsMatchSchema(Class<?> entity) {
        assertThat(entityColumns(entity))
                .containsExactlyInAnyOrderElementsOf(tableColumns(entity.getAnnotation(Table.class).name()));
    }

    // length는 문자열 컬럼만 비교하고 나머지는 null
    private record ColumnSpec(String name, boolean nullable, Integer length, boolean generated) {
    }

    // BaseTimeEntity를 상속하지 않는 엔티티(약관·약관 동의)는 created_at/updated_at을 따로 두거나 두지 않는다
    private List<ColumnSpec> entityColumns(Class<?> entity) {
        Field[] baseFields = BaseTimeEntity.class.isAssignableFrom(entity)
                ? BaseTimeEntity.class.getDeclaredFields()
                : new Field[0];
        return Stream.of(entity.getDeclaredFields(), baseFields)
                .flatMap(Stream::of)
                .filter(field -> !field.isSynthetic() && !Modifier.isStatic(field.getModifiers()))
                // 컬렉션 연관(명세서의 줄 목록)은 이 표의 컬럼이 아니다
                .filter(field -> !field.isAnnotationPresent(OneToMany.class))
                .map(this::toSpec)
                .toList();
    }

    private ColumnSpec toSpec(Field field) {
        if (field.isAnnotationPresent(Id.class)) {
            // 기본키 이름이 id가 아닌 표(연도·날짜·매장·직원이 키)는 @Column 이름
            Column idColumn = field.getAnnotation(Column.class);
            return new ColumnSpec(idColumn != null ? idColumn.name() : "id", false, null, false);
        }
        JoinColumn join = field.getAnnotation(JoinColumn.class);
        if (join != null) {
            return new ColumnSpec(join.name(), join.nullable(), null, !join.insertable());
        }
        Column column = field.getAnnotation(Column.class);
        boolean text = field.getType() == String.class || field.getType().isEnum();
        return new ColumnSpec(column.name(), column.nullable(), text ? column.length() : null, !column.insertable());
    }

    private List<ColumnSpec> tableColumns(String table) {
        return jdbcTemplate.query("""
                SELECT column_name, is_nullable, character_maximum_length, generation_expression
                FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = ?
                """, (rs, rowNum) -> new ColumnSpec(
                rs.getString("column_name"),
                "YES".equals(rs.getString("is_nullable")),
                rs.getObject("character_maximum_length", Integer.class),
                !rs.getString("generation_expression").isEmpty()), table);
    }
}
