import { apiClient } from '@/lib/api';

export interface StaffMember {
  id: number;
  email: string;
  name: string;
  role: string;
  active: boolean;
  phone?: string | null;
}

/** Whether a guardian has agreed to one learner's data being processed. */
export interface LearnerConsent {
  learnerId: number;
  learnerName: string;
  status: 'GIVEN' | 'MISSING' | 'WITHDRAWN';
  guardians: Array<{ id: number; name: string }>;
}

/** A temporary password the school just issued; returned once. */
export interface TemporaryPassword {
  userId: number;
  name: string;
  email: string;
  tempPassword: string;
  expiresAt: string;
}

/** GET /api/analytics/admin — school headline numbers. */
export interface SchoolStats {
  totalTeachers?: number;
  totalLearners?: number;
  totalContent?: number;
}

/** GET /api/analytics/admin/overview — platform headline numbers. */
export interface PlatformOverview {
  institutions?: number;
  totalUsers?: number;
  students?: number;
}

export interface Institution {
  id: number;
  name: string;
}

/** GET /api/engagement/institutions/{id}/summary */
export interface EngagementSummary {
  institutionId: number;
  windowDays: number;
  totalEvents: number;
  activeUsers: number;
  lessonsStarted: number;
  lessonsCompleted: number;
  quizzesCompleted: number;
  assignmentsSubmitted: number;
  examsSubmitted: number;
  tutorInteractions: number;
  accessibilityFeatureUses: number;
}

export interface ImportResult {
  status: string;
  totalRows: number;
  succeededRows: number;
  failedRows: number;
  errors: { row: number; error: string }[];
  guardianCredentials?: { email: string; tempPassword: string; relationship: string; studentEmail: string }[];
  studentCredentials?: { email: string; tempPassword: string }[];
}

export interface SchoolRegistration {
  name: string;
  type: string;
  county: string;
  subCounty?: string;
  adminFirstName: string;
  adminLastName: string;
  adminEmail: string;
  adminPassword: string;
  contactPhone?: string;
}

export interface GuardianLink {
  id: number;
  guardianId: number;
  guardianEmail: string;
  learnerId: number;
  learnerName: string;
  relationship: string;
  active: boolean;
  revoked: boolean;
  expiresAt: string | null;
}

/** Learners in the admin's school (same endpoint teachers use). */
export interface SchoolLearner {
  id: number;
  name: string;
  gradeLevel?: string | null;
}

export interface AuditEntry {
  id: number;
  userId: number | null;
  action: string;
  category: string;
  detail: string | null;
  ipAddress: string | null;
  success: boolean;
  createdAt: string;
}

export interface FeatureFlag {
  enabled: boolean;
  runtimeOverride: boolean | null;
  config?: { enabled?: boolean; description?: string } | null;
}

export interface SystemHealth {
  status: 'HEALTHY' | 'WARNING' | 'DEGRADED' | string;
  timestamp: string;
  database: { healthy: boolean };
  circuits: Record<string, { state: string; failures: number; lastFailureAt: string | null }>;
  openCircuits: string[];
}

export interface WaitlistEntry {
  id: number;
  name: string;
  email: string;
  role: string;
  school: string | null;
  createdAt: string;
}

export interface PlatformInstitution {
  id: number;
  name: string;
  type?: string;
  county?: string | null;
  subCounty?: string | null;
  contactEmail?: string | null;
  status: 'APPROVED' | 'PENDING_APPROVAL' | 'SUSPENDED' | string;
  suspendedReason?: string | null;
  createdAt?: string;
  userCount?: number;
  learnerCount?: number;
  staffCount?: number;
}

export interface PlatformUser {
  id: number;
  email: string;
  name: string;
  role: string;
  institutionId: number | null;
  active: boolean;
  createdAt: string;
}

export interface AiUsageSummary {
  totals: {
    totalRequests: number;
    successful: number;
    failed: number;
    timeouts: number;
    rateLimits: number;
    providerErrors: number;
    upstreamUnavailable: number;
    quotaExceeded: number;
    fallbackResponses: number;
    inputTokens: number | null;
    outputTokens: number | null;
    totalTokens: number | null;
    usageReportedRequests: number;
    usageUnreportedRequests: number;
    avgLatencyMs: number | null;
    p95LatencyMs: number | null;
    estimatedCostUsd: number | null;
    costsEstimated: boolean;
    pricingConfigured: boolean;
    unpricedRequests: number;
  };
  byProvider: Array<{
    provider: string;
    requests: number;
    successful: number;
    failed: number;
    inputTokens: number | null;
    outputTokens: number | null;
    estimatedCostUsd: number | null;
    avgLatencyMs: number | null;
  }>;
  byModel: Array<{
    provider: string;
    model: string;
    requests: number;
    successful: number;
    failed: number;
    inputTokens: number | null;
    outputTokens: number | null;
    estimatedCostUsd: number | null;
    avgLatencyMs: number | null;
  }>;
  byModule: Array<{
    module: string;
    requests: number;
    failed: number;
    inputTokens: number | null;
    outputTokens: number | null;
    estimatedCostUsd: number | null;
    avgLatencyMs: number | null;
  }>;
  bySchool: Array<{
    institutionId: number | null;
    requests: number;
    successful: number;
    failed: number;
    inputTokens: number | null;
    outputTokens: number | null;
    estimatedCostUsd: number | null;
    unpricedRequests: number;
    avgLatencyMs: number | null;
  }>;
  byUser: Array<{
    userId: number | null;
    requests: number;
    failed: number;
    inputTokens: number | null;
    outputTokens: number | null;
    estimatedCostUsd: number | null;
  }>;
  overTime: Array<{
    date: string;
    requests: number;
    failed: number;
    inputTokens: number | null;
    outputTokens: number | null;
    estimatedCostUsd: number | null;
    avgLatencyMs: number | null;
  }>;
  unusualConsumption: Array<{
    institutionId?: number | null;
    userId?: number | null;
    metric: string;
    today: number;
    baselineAverage?: number;
    reason: string;
  }>;
  quotas: Array<{
    institutionId: number | null;
    dailyRequestLimit: number | null;
    monthlyTokenLimit: number | null;
    updatedAt: string;
  }>;
}

export interface DeliveryRow {
  id: number;
  channel: 'SMS' | 'EMAIL';
  institutionId: number | null;
  userId: number | null;
  recipientMasked: string;
  preview: string;
  provider: string;
  status: string;
  attempts: number;
  maxAttempts?: number;
  errorCategory: string | null;
  lastError: string | null;
  providerMessageId?: string | null;
  nextAttemptAt?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface IntegrationHealth {
  name: string;
  selector: string;
  configured: boolean;
  status: string;
  notes: string;
}

export interface BackupStatus {
  configuredDirectory: string;
  status: string;
  latestBackupAt: string | null;
  retentionNote: string;
  backups: Array<{
    fileName: string;
    sizeBytes: number;
    modifiedAt: string;
    ageHours: number;
    checksumFilePresent: boolean;
    checksumVerified: boolean | null;
  }>;
}

export interface ReconciliationEvent {
  id: number;
  reason: string;
  checkoutRequestId: string | null;
  amount: number | null;
  accountReference: string | null;
  detail: string | null;
  status: string;
  resolutionNote: string | null;
  createdAt: string;
  resolvedAt: string | null;
}

export interface FailedPayment {
  id: number;
  checkoutRequestId: string | null;
  phoneMasked: string;
  amount: number;
  reference: string;
  status: string;
  resultDesc: string | null;
  mpesaReceiptNumber: string | null;
  verificationAttempts: number;
  createdAt: string;
}

const platformBase = '/admin/platform';

const staffBase = (institutionId: number) => `/institutions/${institutionId}/staff`;
const linksBase = (institutionId: number, learnerId: number | string) =>
  `/institutions/${institutionId}/learners/${learnerId}/guardian-links`;

export const adminApi = {
  // school
  schoolStats: () => apiClient.get<SchoolStats>('/analytics/admin').then((r) => r.data ?? {}),
  learners: () => apiClient.get<SchoolLearner[]>('/teacher/students').then((r) => r.data ?? []),
  engagement: (institutionId: number, days = 30) =>
    apiClient
      .get<EngagementSummary>(`/engagement/institutions/${institutionId}/summary`, { params: { days } })
      .then((r) => r.data),
  // staff
  staff: (institutionId: number) => apiClient.get<StaffMember[]>(staffBase(institutionId)).then((r) => r.data),
  createStaff: (institutionId: number, staff: { email: string; name: string; role: string }) =>
    apiClient.post<{ tempPassword?: string }>(staffBase(institutionId), staff).then((r) => r.data),
  setStaffActive: (institutionId: number, staffId: number, active: boolean) =>
    apiClient.patch(`${staffBase(institutionId)}/${staffId}/active`, null, { params: { active } }),
  requestStaffReset: (institutionId: number, staffId: number) =>
    apiClient.post(`${staffBase(institutionId)}/${staffId}/password-reset`),
  /** Works for this school's learners, guardians and teachers. */
  issueTemporaryPassword: (institutionId: number, userId: number) =>
    apiClient.post<TemporaryPassword>(`${staffBase(institutionId)}/${userId}/temporary-password`).then((r) => r.data),
  // learners import
  importStudents: (institutionId: number, file: File) => {
    const form = new FormData();
    form.append('file', file);
    return apiClient.post<ImportResult>(`/institutions/${institutionId}/students/import`, form).then((r) => r.data);
  },
  // guardian consent
  learnerConsents: (institutionId: number) =>
    apiClient.get<LearnerConsent[]>(`/institutions/${institutionId}/learner-consents`).then((r) => r.data ?? []),
  recordLearnerConsent: (
    institutionId: number,
    learnerId: number,
    form: { guardianId: number; given: boolean; reference: string },
  ) => apiClient.post(`/institutions/${institutionId}/learner-consents/${learnerId}`, form),
  // guardian links
  guardianLinks: (institutionId: number, learnerId: number | string) =>
    apiClient.get<GuardianLink[]>(linksBase(institutionId, learnerId)).then((r) => r.data),
  revokeLink: (institutionId: number, learnerId: number | string, guardianId: number) =>
    apiClient.post(`${linksBase(institutionId, learnerId)}/${guardianId}/revoke`),
  restoreLink: (institutionId: number, learnerId: number | string, guardianId: number) =>
    apiClient.post(`${linksBase(institutionId, learnerId)}/${guardianId}/restore`),
  makeLinkTemporary: (institutionId: number, learnerId: number | string, guardianId: number, expiresAt: string) =>
    apiClient.post(`${linksBase(institutionId, learnerId)}/${guardianId}/temporary`, null, { params: { expiresAt } }),
  // platform
  platformOverview: () => apiClient.get<PlatformOverview>('/analytics/admin/overview').then((r) => r.data),
  institutions: () => apiClient.get<Institution[]>('/institutions').then((r) => r.data ?? []),
  audit: (category?: string) =>
    apiClient
      .get<AuditEntry[]>('/admin/audit', { params: { category: category || undefined, size: 100 } })
      .then((r) => r.data ?? []),
  flags: () => apiClient.get<Record<string, FeatureFlag>>('/admin/flags').then((r) => r.data ?? {}),
  setFlag: (name: string, enabled: boolean) => apiClient.put(`/admin/flags/${name}/override`, { enabled }),
  clearFlag: (name: string) => apiClient.put(`/admin/flags/${name}/clear`),
  health: () => apiClient.get<SystemHealth>('/system/health').then((r) => r.data),
  waitlist: () =>
    apiClient
      .get<{ data: WaitlistEntry[]; total: number }>('/waitlist/admin', { params: { size: 100 } })
      .then((r) => r.data),
  /** Public: creates an institution and its first SCHOOL_ADMIN. */
  registerSchool: (payload: SchoolRegistration) => apiClient.post('/institutions/register', payload),
  // platform admin operations
  platformInstitutions: () =>
    apiClient.get<PlatformInstitution[]>(`${platformBase}/institutions`).then((r) => r.data ?? []),
  approveInstitution: (id: number) => apiClient.post(`${platformBase}/institutions/${id}/approve`),
  suspendInstitution: (id: number, reason: string) =>
    apiClient.post(`${platformBase}/institutions/${id}/suspend`, null, { params: { reason } }),
  reactivateInstitution: (id: number) => apiClient.post(`${platformBase}/institutions/${id}/reactivate`),
  platformUsers: (params: { q?: string; role?: string; active?: boolean; page?: number; size?: number }) =>
    apiClient
      .get<{ content: PlatformUser[]; total: number; page: number; size: number }>(`${platformBase}/users`, { params })
      .then((r) => r.data),
  setUserActive: (id: number, active: boolean) =>
    apiClient.patch(`${platformBase}/users/${id}/active`, null, { params: { active } }),
  revokeUserSessions: (id: number) => apiClient.post(`${platformBase}/users/${id}/revoke-sessions`),
  reconciliation: (status?: string) =>
    apiClient
      .get<ReconciliationEvent[]>(`${platformBase}/payments/reconciliation`, {
        params: { status: status || undefined },
      })
      .then((r) => r.data ?? []),
  resolveReconciliation: (id: number, status: string, note?: string) =>
    apiClient.post(`${platformBase}/payments/reconciliation/${id}/resolve`, { status, note }),
  failedPayments: (status?: string) =>
    apiClient
      .get<FailedPayment[]>(`${platformBase}/payments/transactions`, { params: { status: status || undefined } })
      .then((r) => r.data ?? []),
  deliveries: (channel: string, status?: string) =>
    apiClient
      .get<DeliveryRow[]>(`${platformBase}/deliveries`, { params: { channel, status: status || undefined } })
      .then((r) => r.data ?? []),
  retrySmsDelivery: (id: number) =>
    apiClient.post<DeliveryRow>(`${platformBase}/deliveries/sms/${id}/retry`).then((r) => r.data),
  integrations: () => apiClient.get<IntegrationHealth[]>(`${platformBase}/integrations`).then((r) => r.data ?? []),
  backupStatus: () => apiClient.get<BackupStatus>(`${platformBase}/system/backups`).then((r) => r.data),
  storageOrphans: (dryRun: boolean) =>
    apiClient
      .get<{
        dryRun: boolean;
        scanned: number;
        referenced: number;
        deleted: number;
        orphans: Array<{ key: string; size: number; lastModified: string | null }>;
      }>(`${platformBase}/storage/orphans`, { params: { dryRun } })
      .then((r) => r.data),
  aiUsage: (params: {
    from?: string;
    to?: string;
    institutionId?: number;
    provider?: string;
    model?: string;
    module?: string;
  }) => apiClient.get<AiUsageSummary>('/admin/ai-usage', { params }).then((r) => r.data),
  setAiQuota: (
    institutionId: number | 'global',
    body: { dailyRequestLimit?: number | null; monthlyTokenLimit?: number | null },
  ) => apiClient.put(`/admin/ai-usage/quotas/${institutionId}`, body),
};

export const adminKeys = {
  schoolStats: ['admin', 'school-stats'] as const,
  learners: ['admin', 'learners'] as const,
  engagement: (institutionId: number) => ['admin', 'engagement', institutionId] as const,
  staff: (institutionId: number) => ['admin', 'staff', institutionId] as const,
  learnerConsents: (institutionId: number) => ['admin', 'learner-consents', institutionId] as const,
  guardianLinks: (institutionId: number, learnerId: number | string) =>
    ['admin', 'guardian-links', institutionId, String(learnerId)] as const,
  platformOverview: ['admin', 'platform-overview'] as const,
  institutions: ['admin', 'institutions'] as const,
  audit: (category: string) => ['admin', 'audit', category] as const,
  flags: ['admin', 'flags'] as const,
  health: ['admin', 'health'] as const,
  waitlist: ['admin', 'waitlist'] as const,
  platformInstitutions: ['admin', 'platform', 'institutions'] as const,
  platformUsers: (q: string, role: string) => ['admin', 'platform', 'users', q, role] as const,
  aiUsage: (filters: { from?: string; to?: string; institutionId?: number; provider?: string; model?: string }) =>
    ['admin', 'ai-usage', filters] as const,
  reconciliation: (status: string) => ['admin', 'reconciliation', status] as const,
  deliveries: (channel: string, status: string) => ['admin', 'deliveries', channel, status] as const,
  integrations: ['admin', 'integrations'] as const,
  backups: ['admin', 'backups'] as const,
};
