import { apiRequest } from '@/api/client';

export interface Me {
  userId: number;
  name: string;
  email: string;
  /** 이메일 인증 여부. 미인증이면 서비스 화면(/stores 아래) 대신 인증 화면으로 보낸다 (RequireVerifiedEmail) */
  emailVerified: boolean;
}

export const getMe = () => apiRequest<Me>('/api/v1/users/me');
