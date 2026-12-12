import type { AgreedTerms, Terms, TermsType } from '@/api/terms';

// 가입 화면 약관 체크 상태. 체크한 약관의 type 집합으로 들고 다닌다

export type CheckedTerms = ReadonlySet<TermsType>;

/** 약관 전문 화면 (새 탭으로 연다) */
export const TERMS_PAGE_PATH: Record<TermsType, string> = {
  SERVICE: '/terms',
  PRIVACY: '/privacy',
};

/** 개별 체크를 켜고 끈다 */
export function toggleTerms(checked: CheckedTerms, type: TermsType): CheckedTerms {
  const next = new Set(checked);
  if (next.has(type)) next.delete(type);
  else next.add(type);
  return next;
}

/** "전체 동의": 켜면 목록 전체, 끄면 전부 해제 */
export function toggleAllTerms(terms: Terms[], on: boolean): CheckedTerms {
  return on ? new Set(terms.map((t) => t.type)) : new Set();
}

/** 목록이 있고 모두 체크돼 있으면 "전체 동의"도 체크로 보인다 */
export function isAllChecked(terms: Terms[], checked: CheckedTerms): boolean {
  return terms.length > 0 && terms.every((t) => checked.has(t.type));
}

/** 필수 약관을 모두 체크해야 가입 버튼이 켜진다. 약관을 못 불러왔으면(빈 목록) 가입할 수 없다 */
export function requiredTermsChecked(terms: Terms[], checked: CheckedTerms): boolean {
  return terms.length > 0 && terms.filter((t) => t.required).every((t) => checked.has(t.type));
}

/** 서버로 보낼 동의 목록: 체크한 약관의 type·version (GET /terms로 받은 버전 그대로) */
export function toAgreedTerms(terms: Terms[], checked: CheckedTerms): AgreedTerms[] {
  return terms.filter((t) => checked.has(t.type)).map(({ type, version }) => ({ type, version }));
}
