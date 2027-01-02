import { apiClient } from '@/lib/api';
import type { RegisterInput, User } from './types';

export const authApi = {
  /** Primes the CSRF cookie. */
  csrf: () => apiClient.get('/auth/csrf'),
  me: () => apiClient.get<User>('/auth/me').then((r) => r.data),
  /** `code` is the two-step code, sent only when the server asked for one. */
  login: (email: string, password: string, code?: string) =>
    apiClient.post<User>('/auth/login', { email, password, code }).then((r) => r.data),
  register: (input: RegisterInput) => apiClient.post('/auth/register', input),
  logout: () => apiClient.post('/auth/logout'),
  forgotPassword: (email: string) => apiClient.post('/auth/forgot-password', { email }),
  changePassword: (currentPassword: string, newPassword: string) =>
    apiClient.post<User>('/auth/change-password', { currentPassword, newPassword }).then((r) => r.data),
  resetPassword: (token: string, newPassword: string) => apiClient.post('/auth/reset-password', { token, newPassword }),
};
