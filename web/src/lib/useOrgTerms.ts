import { createContext, useContext } from 'react';
import { type OrgTerms, termsFor } from '@/lib/orgTerms';

// 매장 하위 화면(AppShell storeType)이 종류를 내려 주면 그 아래 컴포넌트는 useOrgTerms()로 용어를 쓴다.
// 종류를 모르는 곳(매장 밖 화면, 테스트)은 매장 용어. Provider는 components/ui/org-terms-provider.tsx
export const OrgTermsContext = createContext<OrgTerms>(termsFor('STORE'));

export function useOrgTerms() {
  return useContext(OrgTermsContext);
}
