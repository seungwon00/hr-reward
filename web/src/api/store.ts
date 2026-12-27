import { apiRequest } from '@/api/client';

export type StoreRole = 'OWNER' | 'MANAGER' | 'EMPLOYEE';
export type MemberStatus = 'PENDING' | 'ACTIVE' | 'REJECTED' | 'LEFT';
/** 조직 종류. 만들 때 정하고 바꿀 수 없다 */
export type StoreType = 'STORE' | 'ACADEMY';

export interface MyStore {
  storeId: number;
  name: string;
  type: StoreType;
  role: StoreRole;
  status: MemberStatus;
  /** 승인 대기 인원. 승인된 MANAGER 이상에게만 값이 있다 */
  pendingCount: number | null;
  /** 근무 중 인원(본인 포함). pendingCount와 같은 조건 */
  memberCount: number | null;
  /** 내가 받은 사용 가능 쿠폰 수. 승인된 소속에만 값이 있다 */
  availableCouponCount: number | null;
}

export interface StoreCreateRequest {
  name: string;
  type: StoreType;
  businessNumber?: string;
  address?: string;
  phone?: string;
}

export interface StoreCreateResponse {
  storeId: number;
  name: string;
  type: StoreType;
  role: StoreRole;
}

export interface Invitation {
  code: string;
  maxUses: number | null;
  usedCount: number;
  expiresAt: string;
}

export interface InvitationIssueRequest {
  maxUses: number | null;
  expiresInDays: number;
}

export interface StoreJoinResponse {
  storeId: number;
  storeName: string;
  storeType: StoreType;
  memberId: number;
  role: StoreRole;
  status: MemberStatus;
}

export interface StoreMember {
  memberId: number;
  userId: number;
  name: string;
  role: StoreRole;
  status: MemberStatus;
  createdAt: string;
  approvedAt: string | null;
}

const storePath = (storeId: number) => `/api/v1/stores/${storeId}`;
const memberPath = (storeId: number, memberId: number) => `${storePath(storeId)}/members/${memberId}`;

export const getMyStores = () => apiRequest<MyStore[]>('/api/v1/me/stores');

/** 본인이 이 매장·학원에서 나간다 (퇴사 처리). 사장님(OWNER)은 409 M002 */
export const leaveStore = (storeId: number) =>
  apiRequest<void>(`/api/v1/stores/${storeId}/leave`, { method: 'POST' });

export const createStore = (request: StoreCreateRequest) =>
  apiRequest<StoreCreateResponse>('/api/v1/stores', { method: 'POST', body: request });

export const joinStore = (code: string) =>
  apiRequest<StoreJoinResponse>('/api/v1/stores/join', { method: 'POST', body: { code } });

export const getInvitation = (storeId: number) => apiRequest<Invitation>(`${storePath(storeId)}/invitation`);

export const issueInvitation = (storeId: number, request: InvitationIssueRequest) =>
  apiRequest<Invitation>(`${storePath(storeId)}/invitation`, { method: 'POST', body: request });

export const revokeInvitation = (storeId: number) =>
  apiRequest<void>(`${storePath(storeId)}/invitation`, { method: 'DELETE' });

export const getMembers = (storeId: number, status: MemberStatus) =>
  apiRequest<StoreMember[]>(`${storePath(storeId)}/members?status=${status}`);

export const approveMember = (storeId: number, memberId: number) =>
  apiRequest<StoreMember>(`${memberPath(storeId, memberId)}/approve`, { method: 'POST' });

export const rejectMember = (storeId: number, memberId: number) =>
  apiRequest<StoreMember>(`${memberPath(storeId, memberId)}/reject`, { method: 'POST' });

export const resignMember = (storeId: number, memberId: number) =>
  apiRequest<StoreMember>(`${memberPath(storeId, memberId)}/resign`, { method: 'POST' });

export const changeMemberRole = (storeId: number, memberId: number, role: Exclude<StoreRole, 'OWNER'>) =>
  apiRequest<StoreMember>(`${memberPath(storeId, memberId)}/role`, { method: 'PATCH', body: { role } });
