import { apiRequest } from '@/api/client';

/** 매장 쿠폰은 매장 혜택(음료, 식사 등)만 다룬다. 현금성 보상은 급여로 지급한다 */
export interface CouponTemplate {
  templateId: number;
  name: string;
  description: string | null;
  /** 아이콘 키 (lib/couponIcons). null이면 기본 아이콘, 모르는 키도 기본 아이콘으로 보인다 */
  iconKey: string | null;
  /** 발급일 포함 N일 */
  validDays: number;
  active: boolean;
  createdAt: string;
}

export interface CouponTemplateInput {
  name: string;
  description: string;
  validDays: number;
  /** 만들 때: 고른 키(없으면 생략). 수정할 때: 생략이면 그대로, ""이면 지우기 (lib/couponIcons iconKeyChange) */
  iconKey?: string;
}

/** 조회 시점 기준 상태 (만료 판정 포함) */
export type CouponStatus = 'AVAILABLE' | 'USED' | 'EXPIRED' | 'CANCELLED';

/** 내 쿠폰함 탭. EXPIRED 탭에는 지급 취소된 쿠폰도 함께 나온다 */
export type MyCouponTab = 'AVAILABLE' | 'USED' | 'EXPIRED';

export interface Coupon {
  couponId: number;
  /** 직원 쿠폰이면 member*, 학원 학생의 포인트 교환 쿠폰이면 student* (나머지는 null) */
  memberId: number | null;
  memberName: string | null;
  studentId: number | null;
  studentName: string | null;
  templateId: number;
  /** 10자. 화면에는 5자씩 끊어 보여 준다 */
  code: string;
  name: string;
  description: string | null;
  /** 발급 때 스냅샷이 아니라 쿠폰 종류의 지금 아이콘 */
  iconKey: string | null;
  source: 'MANUAL' | 'RULE' | 'EXCHANGE';
  reason: string | null;
  status: CouponStatus;
  issuedAt: string;
  /** 이 시각부터 만료 (마지막 날 다음 날 00:00) */
  expiresAt: string;
  /** 마지막으로 쓸 수 있는 날 */
  lastValidDate: string;
  /** 사용 가능일 때만. 오늘이 마지막 날이면 0 */
  daysLeft: number | null;
  issuedByName: string;
  usedAt: string | null;
  usedByName: string | null;
  cancelledAt: string | null;
  /** 취소됐는데 null이면 시스템 취소(퇴사) */
  cancelledByName: string | null;
  cancelReason: string | null;
}

export interface CouponPage {
  items: Coupon[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

const templatesPath = (storeId: number) => `/api/v1/stores/${storeId}/coupon-templates`;
const couponsPath = (storeId: number) => `/api/v1/stores/${storeId}/coupons`;

export const getCouponTemplates = (storeId: number, includeInactive = false) =>
  apiRequest<CouponTemplate[]>(`${templatesPath(storeId)}?includeInactive=${includeInactive}`);

export const createCouponTemplate = (storeId: number, input: CouponTemplateInput) =>
  apiRequest<CouponTemplate>(templatesPath(storeId), { method: 'POST', body: input });

export const updateCouponTemplate = (storeId: number, templateId: number, input: CouponTemplateInput) =>
  apiRequest<CouponTemplate>(`${templatesPath(storeId)}/${templateId}`, { method: 'PUT', body: input });

export const setCouponTemplateActive = (storeId: number, templateId: number, active: boolean) =>
  apiRequest<CouponTemplate>(`${templatesPath(storeId)}/${templateId}/${active ? 'activate' : 'deactivate'}`, {
    method: 'POST',
  });

/** quantity: 1인당 장수 (1장 = 1회 사용, 수량만큼 따로 발급) */
export const issueCoupons = (storeId: number, templateId: number, memberIds: number[], reason: string, quantity: number) =>
  apiRequest<Coupon[]>(couponsPath(storeId), { method: 'POST', body: { templateId, memberIds, reason, quantity } });

/** 받은 사람 종류: 학원 학생(포인트 교환 쿠폰) / 직원·강사 */
export type CouponRecipient = 'STUDENT' | 'MEMBER';

/**
 * studentId: 학원 학생의 교환 쿠폰만 (memberId와 함께 쓰지 않는다).
 * recipient: 받은 사람 종류로 서버에서 거른다 (없으면 전체, 페이지 수도 거른 기준)
 */
export const searchCoupons = (storeId: number, params: {
  status?: CouponStatus; memberId?: number; studentId?: number; recipient?: CouponRecipient; page?: number; size?: number;
}) => {
  const query = new URLSearchParams();
  if (params.status) query.set('status', params.status);
  if (params.recipient) query.set('recipient', params.recipient);
  if (params.memberId) query.set('memberId', String(params.memberId));
  if (params.studentId) query.set('studentId', String(params.studentId));
  query.set('page', String(params.page ?? 0));
  query.set('size', String(params.size ?? 20));
  return apiRequest<CouponPage>(`${couponsPath(storeId)}?${query}`);
};

export const redeemCoupon = (storeId: number, code: string) =>
  apiRequest<Coupon>(`${couponsPath(storeId)}/redeem`, { method: 'POST', body: { code } });

export const markCouponUsed = (storeId: number, couponId: number) =>
  apiRequest<Coupon>(`${couponsPath(storeId)}/${couponId}/use`, { method: 'POST' });

export const cancelCoupon = (storeId: number, couponId: number, reason: string) =>
  apiRequest<Coupon>(`${couponsPath(storeId)}/${couponId}/cancel`, { method: 'POST', body: { reason } });

export const getMyCoupons = (storeId: number, tab: MyCouponTab) =>
  apiRequest<Coupon[]>(`${couponsPath(storeId)}/me?status=${tab}`);

export const getMyCoupon = (storeId: number, couponId: number) =>
  apiRequest<Coupon>(`${couponsPath(storeId)}/me/${couponId}`);
