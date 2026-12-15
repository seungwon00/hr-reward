import React from 'react';
import type { StoreType } from '@/api/store';
import { termsFor } from '@/lib/orgTerms';
import { OrgTermsContext } from '@/lib/useOrgTerms';

/** 아래 컴포넌트의 화면 용어(매장/학원, 직원/강사)를 이 조직 종류로 정한다 */
export function OrgTermsProvider({ type, children }: { type: StoreType | null | undefined; children: React.ReactNode }) {
  return <OrgTermsContext.Provider value={termsFor(type)}>{children}</OrgTermsContext.Provider>;
}
