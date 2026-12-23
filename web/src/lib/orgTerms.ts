import type { StoreRole, StoreType } from '@/api/store';

// 조직 종류별 화면 용어. 코드·API의 store는 "조직(매장·학원)"을 뜻하고, 화면 글자만 종류에 따라 바꾼다
// (약관 동의는 termsAgreement.ts — 이름이 비슷하지만 다른 것)

export interface OrgTerms {
  type: StoreType;
  /** 매장 / 학원 */
  org: string;
  /** 사장님 / 원장님 */
  owner: string;
  /** 매니저 / 실장님 */
  manager: string;
  /** 직원 / 강사 */
  member: string;
  role: Record<StoreRole, string>;
}

const STORE_TERMS: OrgTerms = {
  type: 'STORE',
  org: '매장',
  owner: '사장님',
  manager: '매니저',
  member: '직원',
  role: { OWNER: '사장님', MANAGER: '매니저', EMPLOYEE: '직원' },
};

const ACADEMY_TERMS: OrgTerms = {
  type: 'ACADEMY',
  org: '학원',
  owner: '원장님',
  manager: '실장님',
  member: '강사',
  role: { OWNER: '원장님', MANAGER: '실장님', EMPLOYEE: '강사' },
};

export const termsFor = (type: StoreType | null | undefined): OrgTerms =>
  type === 'ACADEMY' ? ACADEMY_TERMS : STORE_TERMS;

/** 랜딩 업종 탭·링크의 ?for= 값 → 조직 종류. academy만 학원, 나머지는 매장 */
export const storeTypeFromParam = (forParam: string | null): StoreType => (forParam === 'academy' ? 'ACADEMY' : 'STORE');

type Josa = '이' | '은' | '을' | '과' | '으로';
const WITHOUT_BATCHIM: Record<Josa, string> = { 이: '가', 은: '는', 을: '를', 과: '와', 으로: '로' };

/** 받침에 맞는 조사를 붙인다: josa('강사', '이') → '강사가', josa('직원', '이') → '직원이' */
export function josa(word: string, particle: Josa): string {
  const code = word.charCodeAt(word.length - 1) - 0xac00;
  if (code < 0 || code > 11171) return word + particle;
  const batchim = code % 28;
  // ㄹ 받침 + 으로 → 로
  if (particle === '으로' && batchim === 8) return `${word}로`;
  return word + (batchim === 0 ? WITHOUT_BATCHIM[particle] : particle);
}

/**
 * 학원 화면 용어 (설계 docs/design/academy.md 용어 정의). 화면 문구는 여기서만 정한다. 주소·API 이름(classes, groups)은 그대로
 * - 수업: 요일·시간·담당 강사가 있는 시간표·출석 단위 (예전 화면 이름 "반")
 * - 소속 반: 출석과 상관없는 분류용 묶음 (초등부, 7세 해님반 등)
 */
export const ACADEMY_WORDS = {
  lesson: '수업',
  lessonsMenu: '수업·시간표',
  myLessons: '담당 수업',
  enrolledLessons: '수강 수업',
  lessonHelp: '출석과 시간표는 이 수업 기준이에요',
  group: '소속 반',
  groupHelp: '출석과는 상관없는 묶음이에요 (예: 초등부, 7세 해님반)',
} as const;
