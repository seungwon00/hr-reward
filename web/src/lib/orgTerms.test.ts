import { describe, expect, it } from 'vitest';
import { josa, storeTypeFromParam, termsFor } from '@/lib/orgTerms';

describe('termsFor', () => {
  it('매장 용어', () => {
    expect(termsFor('STORE')).toMatchObject({ org: '매장', owner: '사장님', manager: '매니저', member: '직원' });
    expect(termsFor('STORE').role).toEqual({ OWNER: '사장님', MANAGER: '매니저', EMPLOYEE: '직원' });
  });

  it('학원 용어', () => {
    expect(termsFor('ACADEMY')).toMatchObject({ org: '학원', owner: '원장님', manager: '실장님', member: '강사' });
    expect(termsFor('ACADEMY').role).toEqual({ OWNER: '원장님', MANAGER: '실장님', EMPLOYEE: '강사' });
  });

  it('종류를 모르면 매장 용어', () => {
    expect(termsFor(undefined).org).toBe('매장');
    expect(termsFor(null).org).toBe('매장');
  });
});

describe('josa', () => {
  it.each([
    ['직원', '이', '직원이'],
    ['강사', '이', '강사가'],
    ['직원', '은', '직원은'],
    ['강사', '은', '강사는'],
    ['매니저', '을', '매니저를'],
    ['실장님', '을', '실장님을'],
    ['강사', '과', '강사와'],
    ['학원', '으로', '학원으로'],
    ['강사', '으로', '강사로'],
    ['서울', '으로', '서울로'],
  ] as const)('%s + %s → %s', (word, particle, expected) => {
    expect(josa(word, particle)).toBe(expected);
  });
});

describe('storeTypeFromParam', () => {
  it.each([
    ['academy', 'ACADEMY'],
    ['store', 'STORE'],
    [null, 'STORE'],
    ['ACADEMY', 'STORE'],
  ] as const)('%s → %s', (param, expected) => {
    expect(storeTypeFromParam(param)).toBe(expected);
  });
});
