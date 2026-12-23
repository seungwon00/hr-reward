import { describe, expect, it } from 'vitest';
import type { StudentPin } from '@/api/academy';
import type { MyStore } from '@/api/store';
import { PinCard } from '@/components/academy/pin-card';
import { StoreGroupTabs, StoreNav } from '@/components/store/store-nav';
import { ConsentFormDocument } from '@/pages/ConsentFormPage';
import { hrefs, markup, textOf } from '@/test/markup';

const issued: StudentPin = {
  pin: '5821',
  student: {
    studentId: 7, name: '김민수', grade: 'E3', birthDate: null, age: null, group: null, status: 'ACTIVE',
    pinIssuedAt: '2027-03-02T10:00:00', leftAt: null,
    purgeAfter: null, classes: [],
  },
};

describe('PIN 카드', () => {
  it('학원 이름·학생 이름·학년·PIN을 크게, 남에게 알려 주지 말라는 안내', () => {
    const text = textOf(markup(<PinCard issued={issued} academyName="한빛학원" />));
    expect(text).toContain('한빛학원 출석 번호');
    expect(text).toContain('김민수');
    expect(text).toContain('초3');
    expect(text).toContain('5821');
    expect(text).toContain('다른 사람에게 알려 주지 마세요');
  });
});

describe('보호자 동의서', () => {
  it('문안 버전과 퇴원 후 보유 기간, 철회·거부 권리', () => {
    const text = textOf(markup(<ConsentFormDocument form={{ academyName: '한빛학원', consentVersion: '2026-12-v2', retentionDaysAfterLeave: 365 }} />));
    expect(text).toContain('동의서 문안 2026-12-v2');
    expect(text).toContain('퇴원 후 1년');
    expect(text).toContain('제22조의2');
    expect(text).toContain('동의 철회');
    expect(text).toContain('동의 거부 권리');
    // v2: 생년월일은 선택 항목, 이용 목적에 나이 확인·보호자 동의 필요 여부 확인 (설계 academy.md 15.2)
    expect(text).toContain('생년월일(선택)');
    expect(text).toContain('나이 확인 및 보호자 동의 필요 여부 확인');
    expect(text).toContain('학생 생년월일 (선택)');
    expect(text).toContain('연락처·사진은 받지 않습니다');
    expect(text).not.toContain('생년월일·연락처·사진은 받지 않습니다');
  });
});

describe('학원 메뉴 (StoreNav)', () => {
  const store = (role: MyStore['role']): MyStore => ({
    storeId: 3, name: '한빛학원', type: 'ACADEMY', role, status: 'ACTIVE', pendingCount: 0, memberCount: 1,
    availableCouponCount: null,
  });

  it('원장: 강사 묶음 화면이면 페이지 탭이 보인다 (2단 메뉴 대신)', () => {
    const html = markup(<><StoreNav store={store('OWNER')} current="attendance" /><StoreGroupTabs store={store('OWNER')} current="attendance" /></>);
    expect(html).toContain('aria-label="강사 화면"');
    expect(html).not.toContain('강사 관리');
    expect(hrefs(html)).toEqual(expect.arrayContaining(['/stores/3/today', '/stores/3/students', '/stores/3/classes',
      '/stores/3/schedules', '/stores/3/payroll', '/stores/3/coupons']));
  });

  it('강사: 담당 수업 메뉴, 학생 관리 메뉴 없음', () => {
    const html = markup(<StoreNav store={store('EMPLOYEE')} current="work" />);
    expect(hrefs(html)).toContain('/stores/3/my-classes');
    expect(textOf(html)).toContain('담당 수업');
    expect(hrefs(html)).not.toContain('/stores/3/students');
    expect(textOf(html)).toContain('강사');
  });
});
