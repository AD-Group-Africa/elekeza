import { apiClient } from '@/lib/api';

/** One consent wording, exactly as the backend stores it. */
export interface ConsentPolicyItem {
  type: string;
  text: string;
}

export interface ConsentPolicy {
  version: string;
  consents: ConsentPolicyItem[];
}

/**
 * A consent record. Consent history is append-only on the server: withdrawing
 * sets `withdrawnAt` rather than deleting the row, so the same list is both the
 * current state and the audit trail.
 */
export interface ConsentRecord {
  id: number;
  type: string;
  subjectUserId: number | null;
  policyVersion: string;
  granted: boolean;
  grantedAt: string;
  withdrawnAt: string | null;
  source: string;
}

export interface ErasureResult {
  userId: number;
  alreadyErased: boolean;
  linksRevoked: number;
  consentsWithdrawn: number;
  /** Stored refresh tokens deleted. Not a count of user-visible sessions. */
  refreshTokensRevoked: number;
  /** Server-authored summary of what erasure does and does not remove. */
  note: string;
}

export interface ErasureHistoryEntry {
  id: number;
  reason: string;
  requestedAt: string;
  completedAt: string | null;
  linksRevoked: number;
  consentsWithdrawn: number;
  alreadyErased: boolean;
}

export const privacyApi = {
  policy: () => apiClient.get<ConsentPolicy>('/privacy/policy').then((r) => r.data),

  /** Every record for this account, including withdrawn ones. */
  mine: () =>
    apiClient
      .get<ConsentRecord[]>('/privacy/consent')
      .then((r) => (Array.isArray(r.data) ? r.data : [])),

  active: () =>
    apiClient
      .get<ConsentRecord[]>('/privacy/consent/active')
      .then((r) => (Array.isArray(r.data) ? r.data : [])),

  /**
   * `subjectUserId` must be the learner the consent is about. It is required for
   * a guardian consenting on a child's behalf — the server checks an active
   * guardian link for that learner and refuses an unnamed learner consent.
   */
  grant: (type: string, subjectUserId?: number) =>
    apiClient.post<ConsentRecord>('/privacy/consent', { type, subjectUserId }).then((r) => r.data),

  withdraw: (id: number) =>
    apiClient.post<ConsentRecord>(`/privacy/consent/${id}/withdraw`).then((r) => r.data),

  eraseSelf: (reason?: string) =>
    apiClient.post<ErasureResult>('/privacy/erasure', { reason }).then((r) => r.data),

  history: () =>
    apiClient
      .get<ErasureHistoryEntry[]>('/privacy/erasure/history')
      .then((r) => (Array.isArray(r.data) ? r.data : [])),
};

export const privacyKeys = {
  all: ['privacy'] as const,
  policy: ['privacy', 'policy'] as const,
  active: ['privacy', 'active'] as const,
  history: ['privacy', 'consent-history'] as const,
  erasureHistory: ['privacy', 'erasure-history'] as const,
};
