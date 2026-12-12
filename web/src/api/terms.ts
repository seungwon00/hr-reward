import { apiRequest } from '@/api/client';

export type TermsType = 'SERVICE' | 'PRIVACY';

/** 현재 시행 중인 약관 (GET /api/v1/terms) */
export interface Terms {
  type: TermsType;
  version: string;
  title: string;
  required: boolean;
  effectiveAt: string;
}

export interface AgreedTerms {
  type: TermsType;
  version: string;
}

export const getTerms = () => apiRequest<Terms[]>('/api/v1/terms', { auth: false });
