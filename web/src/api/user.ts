import { apiRequest } from '@/api/client';

/** STANDARD: 일반 계정(이메일), CHILD: 학생 계정(로그인 ID, 학생 화면만) */
export type AccountType = 'STANDARD' | 'CHILD';

export interface Me {
  userId: number;
  name: string;
  accountType: AccountType;
  /** 일반 계정만. 학생 계정은 null */
  email: string | null;
  /** 학생 계정만. 일반 계정은 null */
  loginId: string | null;
  /** 이메일 인증 여부. 미인증이면 서비스 화면(/stores 아래) 대신 인증 화면으로 보낸다 (RequireVerifiedEmail). 학생 계정은 항상 false */
  emailVerified: boolean;
}

export const getMe = () => apiRequest<Me>('/api/v1/users/me');
