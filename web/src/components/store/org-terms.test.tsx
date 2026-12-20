import { describe, expect, it } from 'vitest';
import type { MyStore, StoreType } from '@/api/store';
import { StoreNav } from '@/components/store/store-nav';
import { CouponPolicyNotice } from '@/components/coupon/coupon-shared';
import { pendingReasonLabel, resultMessage } from '@/lib/correction';
import { termsFor } from '@/lib/orgTerms';
import { OrgTermsProvider } from '@/components/ui/org-terms-provider';
import { markup, textOf } from '@/test/markup';

const store = (type: StoreType, role: MyStore['role'] = 'OWNER'): MyStore => ({
  storeId: 1, name: '한빛', type, role, status: 'ACTIVE', pendingCount: 0, memberCount: 1, availableCouponCount: null,
});

describe('매장 하위 화면 용어 (매장/학원)', () => {
  it('메뉴: 매장은 사장님, 학원은 원장님·강사. 관리 메뉴는 둘 다 "설정". 처음 링크는 "내 일터"', () => {
    const storeNav = textOf(markup(<StoreNav store={store('STORE')} current="work" />));
    const academyNav = textOf(markup(<StoreNav store={store('ACADEMY')} current="work" />));

    expect(storeNav).toContain('설정');
    expect(storeNav).toContain('사장님');
    expect(academyNav).toContain('설정');
    expect(academyNav).toContain('원장님');
    expect(academyNav).toContain('강사');
    expect(academyNav).not.toContain('매장');
    expect(academyNav).toContain('내 일터');
  });

  it('학원 매니저 배지는 실장님, 직원 배지는 강사', () => {
    expect(textOf(markup(<StoreNav store={store('ACADEMY', 'MANAGER')} current="work" />))).toContain('실장님');
    expect(textOf(markup(<StoreNav store={store('ACADEMY', 'EMPLOYEE')} current="work" />))).toContain('강사');
  });

  it('용어 Provider(AppShell storeType이 감싼다) 아래 컴포넌트는 그 조직 용어를 쓴다', () => {
    const inAcademy = (node: React.ReactNode) => textOf(markup(<OrgTermsProvider type="ACADEMY">{node}</OrgTermsProvider>));

    expect(inAcademy(<CouponPolicyNotice />)).toContain('학원 혜택');
    expect(textOf(markup(<CouponPolicyNotice />))).toContain('매장 혜택');
  });

  it('수정 안내 문구도 용어를 따른다 (조사 포함)', () => {
    const academy = termsFor('ACADEMY');
    expect(pendingReasonLabel('APPROVAL_MODE', academy)).toBe('승인 후 반영 학원');
    expect(pendingReasonLabel('MANAGER_REVIEWED', academy)).toBe('원장님이 확인한 기록');
    expect(resultMessage({ result: 'PENDING', pendingReason: 'APPROVAL_MODE' } as never, academy))
      .toBe('승인 요청을 보냈어요. 원장님이나 실장님이 승인하면 반영돼요.');
    expect(resultMessage({ result: 'PENDING', pendingReason: 'APPROVAL_MODE' } as never))
      .toBe('승인 요청을 보냈어요. 사장님이나 매니저가 승인하면 반영돼요.');
  });
});
