import { apiRequest } from '@/api/client';

export interface Me {
  userId: number;
  name: string;
  email: string;
}

export const getMe = () => apiRequest<Me>('/api/v1/users/me');
