import { apiRequest } from '@/api/client';
import type { NextItem } from '@/api/studentPoints';

// 학원 출석 태블릿. 태블릿 API(/api/v1/kiosk)는 사용자 토큰 없이 HttpOnly 쿠키(hr_kiosk)로만 인증한다:
// auth:false로 Authorization 헤더를 붙이지 않고, 쿠키는 credentials:'include'로 실린다

export interface KioskMe {
  academyName: string;
  deviceName: string;
  /** 지금 새로 발급하는 PIN 길이. 예전에 받은 다른 길이 PIN도 입력할 수 있다 */
  pinLength: 4 | 6;
}

export type VisitAction = 'CHECK_IN' | 'CHECK_OUT';

export interface KioskLookup {
  confirmId: string;
  studentName: string;
  action: VisitAction;
  expiresInSeconds: number;
}

export interface KioskPoints {
  /** 이번 등원·하원으로 받은 포인트 (없으면 0) */
  earned: number;
  balance: number;
  /** 다음 적립까지 가장 가까운 포인트 규칙 (규칙이 없으면 null). points: 그때 받는 포인트 */
  nextReward: { ruleName: string; iconKey: string | null; remaining: number; points: number } | null;
  /** 다음 목표 교환 상품 (켜진 상품이 없으면 null → nextReward로 안내) */
  nextItem: NextItem | null;
}

/** 결과 화면 */
export interface VisitResult {
  studentName: string;
  action: VisitAction;
  at: string;
  /** 학원 설정 "태블릿에 포인트 보여 주기"가 꺼져 있으면 null */
  points: KioskPoints | null;
}

const KIOSK = '/api/v1/kiosk';
const kiosk = { auth: false } as const;

export const kioskPair = (code: string) =>
  apiRequest<KioskMe>(`${KIOSK}/pair`, { ...kiosk, method: 'POST', body: { code } });

export const kioskMe = () => apiRequest<KioskMe>(`${KIOSK}/me`, kiosk);

export const kioskLookup = (pin: string) =>
  apiRequest<KioskLookup>(`${KIOSK}/lookup`, { ...kiosk, method: 'POST', body: { pin } });

export const kioskConfirm = (confirmId: string) =>
  apiRequest<VisitResult>(`${KIOSK}/confirm`, { ...kiosk, method: 'POST', body: { confirmId } });

export const kioskCancel = (confirmId: string) =>
  apiRequest<void>(`${KIOSK}/cancel`, { ...kiosk, method: 'POST', body: { confirmId } });

// --- 원장·실장 화면: 태블릿 관리 ---

export type KioskDeviceStatus = 'PAIRING' | 'ACTIVE' | 'LOCKED' | 'REVOKED';

export interface KioskDevice {
  deviceId: number;
  name: string;
  status: KioskDeviceStatus;
  pairingExpiresAt: string | null;
  pairedAt: string | null;
  /** 1분 단위로만 갱신된다 */
  lastSeenAt: string | null;
  lockedAt: string | null;
  revokedAt: string | null;
}

/** 발급 직후 한 번만 받는 연결 코드 원문 (10분, 1회용) */
export interface KioskPairingCode {
  device: KioskDevice;
  pairingCode: string;
  expiresAt: string;
}

const devices = (storeId: number) => `/api/v1/stores/${storeId}/kiosk-devices`;

export const getKioskDevices = (storeId: number) => apiRequest<KioskDevice[]>(devices(storeId));

export const addKioskDevice = (storeId: number, name: string) =>
  apiRequest<KioskPairingCode>(devices(storeId), { method: 'POST', body: { name } });

export const reissuePairingCode = (storeId: number, deviceId: number) =>
  apiRequest<KioskPairingCode>(`${devices(storeId)}/${deviceId}/pairing-code`, { method: 'POST' });

export const revokeKioskDevice = (storeId: number, deviceId: number) =>
  apiRequest<KioskDevice>(`${devices(storeId)}/${deviceId}/revoke`, { method: 'POST' });

export const unlockKioskDevice = (storeId: number, deviceId: number) =>
  apiRequest<KioskDevice>(`${devices(storeId)}/${deviceId}/unlock`, { method: 'POST' });
