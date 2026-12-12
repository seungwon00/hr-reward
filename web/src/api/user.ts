import { apiRequest } from '@/api/client';

export interface Me {
  userId: number;
  name: string;
  email: string;
  /** 이메일 인증 여부. 미인증이면 배너를 보이고 매장 만들기를 막는다 */
  emailVerified: boolean;
}

export const getMe = () => apiRequest<Me>('/api/v1/users/me');
