import { apiClient } from '@/lib/api';

export interface TwoStepStatus {
  enabled: boolean;
  /** Only platform administrators can use it. */
  available: boolean;
}

export const twoStepApi = {
  status: () => apiClient.get<TwoStepStatus>('/account/two-step').then((r) => r.data),
  setup: (password: string) =>
    apiClient.post<{ secret: string; otpauthUri: string }>('/account/two-step/setup', { password }).then((r) => r.data),
  /** Returns recovery codes, which the server never shows again. */
  enable: (code: string) =>
    apiClient.post<{ recoveryCodes: string[] }>('/account/two-step/enable', { code }).then((r) => r.data),
  disable: (password: string, code: string) => apiClient.post('/account/two-step/disable', { password, code }),
};

export const twoStepKeys = { status: ['account', 'two-step'] as const };
