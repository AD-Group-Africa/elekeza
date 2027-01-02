'use client';

import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, Card, LoadError, LoadingState, PageHeader } from '@/components/ui';
import { formatKes } from '@/lib/format';
import { billingApi, billingKeys } from '../api';
import { MpesaPayment } from '../components/MpesaPayment';
import { PaymentHistory } from '../components/PaymentHistory';
import { PlanBadge, planSentence } from '../components/PlanStatus';

/** The school's own Elekeza plan. School fees paid by parents are a separate page. */
export default function SchoolPlanScreen() {
  const queryClient = useQueryClient();
  const { data, isLoading, refetch } = useQuery({ queryKey: billingKeys.school, queryFn: billingApi.school });

  if (isLoading) return <LoadingState />;
  if (!data) return <LoadError what="your plan" onRetry={refetch} />;

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <PageHeader title="Subscription" description="Your school's Elekeza plan. Parents do not pay separately." />

      <Card>
        <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
          <h2 className="text-lg font-semibold">{data.plan ? data.plan.name : 'Your plan'}</h2>
          <PlanBadge state={data.standing.state} />
        </div>
        <p>{planSentence(data.standing)}</p>
        {data.plan && data.amount !== null && (
          <p className="mt-2 text-fg-muted">
            {formatKes(data.amount)} for one term ({data.months} months), based on your {data.learners}{' '}
            {data.learners === 1 ? 'learner' : 'learners'}. Paying early adds to the time you have left.
          </p>
        )}
      </Card>

      <Card>
        <h2 className="mb-4 text-lg font-semibold">Pay for a term</h2>
        {data.amount === null ? (
          <Alert tone="info">Your school is larger than our plans. Please contact Elekeza for a price.</Alert>
        ) : (
          <MpesaPayment
            id="school"
            amount={data.amount}
            practiceMode={data.practiceMode}
            start={billingApi.paySchool}
            check={billingApi.schoolPayment}
            onPaid={() => void queryClient.invalidateQueries({ queryKey: billingKeys.school })}
          />
        )}
      </Card>

      <Card>
        <h2 className="mb-2 text-lg font-semibold">Payments and receipts</h2>
        <PaymentHistory payments={data.payments} paidFor="School plan" />
      </Card>
    </div>
  );
}
