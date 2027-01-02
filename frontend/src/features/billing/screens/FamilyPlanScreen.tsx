'use client';

import Link from 'next/link';
import { useState } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, Card, LoadError, LoadingState, PageHeader } from '@/components/ui';
import { getErrorStatus } from '@/lib/api';
import { formatKes } from '@/lib/format';
import { billingApi, billingKeys, type FamilyChild, type Plan } from '../api';
import { AddChildForm } from '../components/AddChildForm';
import { MpesaPayment } from '../components/MpesaPayment';
import { PaymentHistory } from '../components/PaymentHistory';
import { PlanBadge, planSentence } from '../components/PlanStatus';

function ChildPlan({
  child,
  plan,
  practiceMode,
  onPaid,
}: {
  child: FamilyChild;
  plan: Plan;
  practiceMode: boolean;
  onPaid: () => void;
}) {
  const [period, setPeriod] = useState<'MONTH' | 'TERM'>('MONTH');
  const choices = [
    { value: 'MONTH' as const, label: 'One month', price: plan.priceMonthly },
    { value: 'TERM' as const, label: 'One term (4 months)', price: plan.priceTerm },
  ];
  const amount = choices.find((c) => c.value === period)!.price;

  return (
    <Card role="region" aria-labelledby={`child-${child.id}`}>
      <div className="mb-2 flex flex-wrap items-center justify-between gap-2">
        <h2 id={`child-${child.id}`} className="text-lg font-semibold">
          {child.name}
        </h2>
        <PlanBadge state={child.standing.state} />
      </div>
      <p>{planSentence(child.standing)}</p>
      <p className="mt-1 text-sm text-fg-muted">
        Signs in with <span className="font-semibold text-fg">{child.signInName}</span>
      </p>
      <p className="mt-1 text-sm">
        <Link href={`/guardian/wards/${child.id}`} className="underline underline-offset-2 hover:no-underline">
          See progress or change learning support<span className="sr-only"> for {child.name}</span>
        </Link>
      </p>

      <fieldset className="mt-5">
        <legend className="mb-2 font-semibold">Pay for</legend>
        <div className="grid gap-3 sm:grid-cols-2">
          {choices.map((c) => (
            <label key={c.value} className="flex cursor-pointer items-center gap-3 rounded-lg border border-line p-3">
              <input
                type="radio"
                name={`period-${child.id}`}
                value={c.value}
                checked={period === c.value}
                onChange={() => setPeriod(c.value)}
                className="h-5 w-5"
              />
              <span>
                {c.label}
                <span className="block font-semibold">{formatKes(c.price)}</span>
              </span>
            </label>
          ))}
        </div>
      </fieldset>
      <div className="mt-4">
        <MpesaPayment
          id={`child-${child.id}`}
          amount={amount}
          practiceMode={practiceMode}
          start={(phone) => billingApi.payChild(child.id, phone, period)}
          check={billingApi.familyPayment}
          onPaid={onPaid}
        />
      </div>

      {child.payments.length > 0 && (
        <div className="mt-6">
          <h3 className="mb-1 font-semibold">Payments and receipts</h3>
          <PaymentHistory payments={child.payments} paidFor={child.name} />
        </div>
      )}
    </Card>
  );
}

/** Parents whose child has no school on Elekeza: add the child, pay, see receipts. */
export default function FamilyPlanScreen() {
  const queryClient = useQueryClient();
  const [added, setAdded] = useState<FamilyChild | null>(null);
  const { data, error, isLoading, refetch } = useQuery({ queryKey: billingKeys.family, queryFn: billingApi.family });
  const refresh = () => void queryClient.invalidateQueries({ queryKey: billingKeys.family });

  if (isLoading) return <LoadingState />;
  if (getErrorStatus(error) === 404) {
    return (
      <div className="mx-auto max-w-2xl">
        <PageHeader title="Family plan" />
        <Alert tone="info">
          The Family plan is not available yet. Your child&apos;s school gives them access to Elekeza.
        </Alert>
      </div>
    );
  }
  if (!data) return <LoadError what="your family plan" onRetry={refetch} />;

  return (
    <div className="mx-auto max-w-2xl space-y-6">
      <PageHeader
        title="Family plan"
        description="For children who learn with Elekeza at home, without their school."
      />

      {data.coveredBySchool.length > 0 && (
        <Alert tone="success">
          {data.coveredBySchool.join(', ')}: the school gives access to Elekeza, so you do not need to pay.
        </Alert>
      )}
      {added && (
        <Alert tone="success">
          {added.name} can now sign in with <strong>{added.signInName}</strong> and the password you chose. Pay below so
          they can start lessons.
        </Alert>
      )}

      {data.plan &&
        data.children.map((child) => (
          <ChildPlan key={child.id} child={child} plan={data.plan!} practiceMode={data.practiceMode} onPaid={refresh} />
        ))}

      <Card>
        <h2 className="mb-4 text-lg font-semibold">
          {data.children.length === 0 ? 'Add your child' : 'Add another child'}
        </h2>
        <AddChildForm
          onAdded={(child) => {
            setAdded(child);
            refresh();
          }}
        />
      </Card>
    </div>
  );
}
