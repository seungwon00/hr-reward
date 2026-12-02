import { describe, expect, it } from 'vitest';
import type { MemberStatus, StoreRole } from '@/api/store';
import { canChangeRole, canManageStore, canResign, canUseWork } from '@/lib/storeRole';

describe('canUseWork (승인된 소속이면 역할 무관)', () => {
  it.each<[MemberStatus, boolean]>([
    ['ACTIVE', true],
    ['PENDING', false],
    ['REJECTED', false],
    ['LEFT', false],
  ])('%s → %s', (status, expected) => {
    expect(canUseWork(status)).toBe(expected);
  });
});

describe('canManageStore', () => {
  it.each<[StoreRole, MemberStatus, boolean]>([
    ['OWNER', 'ACTIVE', true],
    ['MANAGER', 'ACTIVE', true],
    ['EMPLOYEE', 'ACTIVE', false],
    ['MANAGER', 'PENDING', false],
    ['OWNER', 'LEFT', false],
  ])('%s / %s → %s', (role, status, expected) => {
    expect(canManageStore(role, status)).toBe(expected);
  });
});

describe('canChangeRole', () => {
  it.each<[StoreRole, StoreRole, boolean]>([
    ['OWNER', 'MANAGER', true],
    ['OWNER', 'EMPLOYEE', true],
    ['OWNER', 'OWNER', false],
    ['MANAGER', 'EMPLOYEE', false],
    ['MANAGER', 'MANAGER', false],
  ])('%s → %s : %s', (me, target, expected) => {
    expect(canChangeRole(me, target)).toBe(expected);
  });
});

describe('canResign (자기보다 낮은 역할만)', () => {
  it.each<[StoreRole, StoreRole, boolean]>([
    ['OWNER', 'MANAGER', true],
    ['OWNER', 'EMPLOYEE', true],
    ['OWNER', 'OWNER', false],
    ['MANAGER', 'EMPLOYEE', true],
    ['MANAGER', 'MANAGER', false],
    ['MANAGER', 'OWNER', false],
  ])('%s → %s : %s', (me, target, expected) => {
    expect(canResign(me, target)).toBe(expected);
  });
});
