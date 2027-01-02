import { useQuery } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';

export interface Plan {
  code: string;
  name: string;
  audience: 'SCHOOL' | 'FAMILY';
  maxLearners: number;
  priceMonthly: number;
  priceTerm: number;
  extraLearnerPrice: number;
}

/** GRACE: ended up to two weeks ago and everything still works. ENDED: no new lessons. */
export type PlanState = 'NONE' | 'ACTIVE' | 'GRACE' | 'ENDED';

export interface Standing {
  state: PlanState;
  /** The moment the paid time ends. */
  endsAt: string | null;
  /** The moment new lessons stop. */
  blockedFrom: string | null;
}

export interface PlanPayment {
  id: number;
  progress: 'WAITING' | 'CHECKING' | 'PAID' | 'FAILED';
  amount: number;
  planName: string;
  learners: number;
  receiptNumber: string;
  mpesaReceipt: string | null;
  paidAt: string | null;
  paidFrom: string | null;
  paidUntil: string | null;
}

export interface SchoolPlan {
  standing: Standing;
  learners: number;
  /** Null when the school is larger than any plan. */
  plan: Plan | null;
  amount: number | null;
  months: number;
  practiceMode: boolean;
  payments: PlanPayment[];
}

export interface FamilyChild {
  id: number;
  name: string;
  signInName: string;
  standing: Standing;
  payments: PlanPayment[];
}

export interface Family {
  plan: Plan | null;
  practiceMode: boolean;
  children: FamilyChild[];
  coveredBySchool: string[];
}

export interface HomeLibrary {
  canStart: boolean;
  lessons: Array<{ id: number; title: string; opened: boolean }>;
}

export interface BillingOverview {
  familyEnabled: boolean;
  practiceMode: boolean;
  plans: Plan[];
  schools: Array<{
    id: number;
    name: string;
    learners: number;
    planName: string | null;
    amount: number | null;
    standing: Standing;
  }>;
}

const data = <T>(request: Promise<{ data: T }>) => request.then((r) => r.data);

export const billingApi = {
  options: () => data(apiClient.get<{ familyEnabled: boolean; plans: Plan[] }>('/billing/plans')),

  school: () => data(apiClient.get<SchoolPlan>('/billing/school')),
  paySchool: (phone: string) => data(apiClient.post<PlanPayment>('/billing/school/pay', { phone })),
  schoolPayment: (id: number) => data(apiClient.get<PlanPayment>(`/billing/school/payments/${id}`)),

  family: () => data(apiClient.get<Family>('/family')),
  addChild: (child: { name: string; password: string; supportNeed: string; consent: boolean }) =>
    data(apiClient.post<FamilyChild>('/family/children', child)),
  changeSupportNeed: (childId: number, sneType: string) =>
    apiClient.put(`/family/children/${childId}/support-need`, { sneType }),
  payChild: (childId: number, phone: string, period: 'MONTH' | 'TERM') =>
    data(apiClient.post<PlanPayment>(`/family/children/${childId}/pay`, { phone, period })),
  familyPayment: (id: number) => data(apiClient.get<PlanPayment>(`/family/payments/${id}`)),
  library: () => data(apiClient.get<HomeLibrary>('/family/library')),
  startLesson: (id: number) => apiClient.post(`/family/library/${id}/start`, {}),

  /** Only a developer's own server answers this; it pretends Safaricom confirmed. */
  confirmPractice: (id: number) => apiClient.post(`/practice-payments/${id}/confirm`, {}),

  overview: () => data(apiClient.get<BillingOverview>('/billing/admin/overview')),
  changePrice: (
    code: string,
    price: { priceMonthly: number; priceTerm: number; maxLearners: number; extraLearnerPrice: number },
  ) => data(apiClient.put<Plan>(`/billing/admin/plans/${code}`, price)),
  coverSchool: (id: number, until: string, reason: string) =>
    data(apiClient.put<Standing>(`/billing/admin/schools/${id}/covered-until`, { until, reason })),
  libraryCandidates: () =>
    data(
      apiClient.get<Array<{ id: number; title: string; included: boolean; reviewed: boolean }>>(
        '/family/admin/library',
      ),
    ),
  setInLibrary: (id: number, included: boolean) => apiClient.put(`/family/admin/library/${id}`, { included }),
};

export const billingKeys = {
  options: ['billing', 'options'] as const,
  school: ['billing', 'school'] as const,
  family: ['billing', 'family'] as const,
  library: ['billing', 'library'] as const,
  overview: ['billing', 'overview'] as const,
  candidates: ['billing', 'candidates'] as const,
  payment: (id: number) => ['billing', 'payment', id] as const,
};

/** Whether parents can sign up and pay by themselves on this server. */
export function useFamilyEnabled(ask = true): boolean {
  const { data: options } = useQuery({
    queryKey: billingKeys.options,
    queryFn: billingApi.options,
    enabled: ask,
    staleTime: 60 * 60 * 1000,
  });
  return options?.familyEnabled ?? false;
}
