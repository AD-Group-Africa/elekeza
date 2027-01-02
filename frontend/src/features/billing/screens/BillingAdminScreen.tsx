'use client';

import { useState } from 'react';
import Link from 'next/link';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, Button, Card, Field, LoadError, LoadingState, PageHeader, Select, TextInput } from '@/components/ui';
import { ROUTES } from '@/config/routes';
import { getErrorMessage } from '@/lib/api';
import { formatDate, formatKes } from '@/lib/format';
import { billingApi, billingKeys, type BillingOverview, type Plan } from '../api';
import { PlanBadge } from '../components/PlanStatus';

function PriceForm({ plan }: { plan: Plan }) {
  const queryClient = useQueryClient();
  const family = plan.audience === 'FAMILY';
  const [values, setValues] = useState({
    priceMonthly: plan.priceMonthly,
    priceTerm: plan.priceTerm,
    maxLearners: plan.maxLearners,
    extraLearnerPrice: plan.extraLearnerPrice,
  });
  const save = useMutation({
    mutationFn: () => billingApi.changePrice(plan.code, values),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: billingKeys.overview }),
  });
  const fields: Array<{ key: keyof typeof values; label: string }> = family
    ? [
        { key: 'priceMonthly', label: 'KES a month' },
        { key: 'priceTerm', label: 'KES a term' },
      ]
    : [
        { key: 'priceTerm', label: 'KES a term' },
        { key: 'maxLearners', label: 'Learners included' },
        ...(plan.extraLearnerPrice > 0 ? [{ key: 'extraLearnerPrice' as const, label: 'KES per extra learner' }] : []),
      ];

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        save.mutate();
      }}
      className="border-t border-line py-4 first:border-0"
    >
      <h3 className="mb-2 font-semibold">{plan.name}</h3>
      <div className="flex flex-wrap items-end gap-3">
        {fields.map(({ key, label }) => (
          <Field key={key} id={`${plan.code}-${key}`} label={label}>
            <TextInput
              id={`${plan.code}-${key}`}
              type="number"
              min={1}
              step={1}
              value={values[key]}
              onChange={(e) => setValues((v) => ({ ...v, [key]: Number(e.target.value) }))}
              className="w-36"
            />
          </Field>
        ))}
        <Button type="submit" variant="secondary" loading={save.isPending} aria-label={`Save ${plan.name} price`}>
          Save
        </Button>
      </div>
      {save.isSuccess && (
        <Alert tone="success" className="mt-2">
          Saved. New payments use this price.
        </Alert>
      )}
      {save.isError && (
        <Alert tone="error" className="mt-2">
          {getErrorMessage(save.error, 'Could not save the price.')}
        </Alert>
      )}
    </form>
  );
}

function CoverForm({ schools }: { schools: BillingOverview['schools'] }) {
  const queryClient = useQueryClient();
  const [school, setSchool] = useState('');
  const [until, setUntil] = useState('');
  const [reason, setReason] = useState('');
  const save = useMutation({
    mutationFn: () => billingApi.coverSchool(Number(school), until, reason),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: billingKeys.overview }),
  });

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        save.mutate();
      }}
      className="grid gap-4 sm:grid-cols-2"
    >
      <Field id="cover-school" label="School">
        <Select id="cover-school" value={school} onChange={(e) => setSchool(e.target.value)} required>
          <option value="">Choose a school</option>
          {schools.map((s) => (
            <option key={s.id} value={s.id}>
              {s.name}
            </option>
          ))}
        </Select>
      </Field>
      <Field id="cover-until" label="Last day covered">
        <TextInput id="cover-until" type="date" value={until} onChange={(e) => setUntil(e.target.value)} required />
      </Field>
      <Field id="cover-reason" label="Reason, for example pilot or paid by bank">
        <TextInput
          id="cover-reason"
          value={reason}
          onChange={(e) => setReason(e.target.value)}
          required
          minLength={3}
        />
      </Field>
      <div className="flex items-end">
        <Button type="submit" loading={save.isPending}>
          Set date
        </Button>
      </div>
      {save.isSuccess && <Alert tone="success">Saved.</Alert>}
      {save.isError && <Alert tone="error">{getErrorMessage(save.error, 'Could not save the date.')}</Alert>}
    </form>
  );
}

function LibraryPicker() {
  const queryClient = useQueryClient();
  const { data: lessons = [] } = useQuery({ queryKey: billingKeys.candidates, queryFn: billingApi.libraryCandidates });
  const change = useMutation({
    mutationFn: ({ id, included }: { id: number; included: boolean }) => billingApi.setInLibrary(id, included),
    onSettled: () => queryClient.invalidateQueries({ queryKey: billingKeys.candidates }),
  });

  if (lessons.length === 0)
    return (
      <p className="text-sm text-fg-muted">
        No lessons yet. Add lessons from this platform account under Content, then choose them here. A school&apos;s
        lessons never appear, because they belong to the school.
      </p>
    );
  return (
    <ul className="space-y-2">
      {lessons.map((l) => (
        <li key={l.id} className="flex flex-wrap items-center gap-3">
          <label className="flex cursor-pointer items-center gap-3">
            <input
              type="checkbox"
              checked={l.included}
              disabled={!l.included && !l.reviewed}
              onChange={(e) => change.mutate({ id: l.id, included: e.target.checked })}
              className="h-5 w-5 rounded"
            />
            {l.title}
          </label>
          {!l.reviewed && (
            <Link
              href={ROUTES.editLesson(l.id)}
              className="text-sm underline"
              aria-label={`Check this lesson first: ${l.title}`}
            >
              Check this lesson first
            </Link>
          )}
        </li>
      ))}
    </ul>
  );
}

/** Platform administrators: prices, which schools have paid, free periods and the home library. */
export default function BillingAdminScreen() {
  const { data, isLoading, refetch } = useQuery({ queryKey: billingKeys.overview, queryFn: billingApi.overview });
  if (isLoading) return <LoadingState />;
  if (!data) return <LoadError what="plans and payments" onRetry={refetch} />;

  return (
    <div className="mx-auto max-w-4xl space-y-6">
      <PageHeader title="Plans and payments" />
      {data.practiceMode && <Alert tone="warning">M-Pesa is in practice mode. No real payment can be made.</Alert>}

      <Card>
        <h2 className="mb-1 text-lg font-semibold">Schools</h2>
        <p className="mb-3 text-sm text-fg-muted">
          A school with no plan can use everything. Set a date to start the clock, for example the last day of a pilot.
        </p>
        <div className="overflow-x-auto" tabIndex={0} role="region" aria-label="Schools and their plans">
          <table className="w-full text-left text-sm">
            <thead className="text-fg-muted">
              <tr>
                {['School', 'Learners', 'Price a term', 'Status', 'Paid until'].map((h) => (
                  <th key={h} scope="col" className="py-2 pr-4 font-medium">
                    {h}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {data.schools.map((s) => (
                <tr key={s.id} className="border-t border-line">
                  <td className="py-2 pr-4">{s.name}</td>
                  <td className="py-2 pr-4">{s.learners}</td>
                  <td className="py-2 pr-4">{s.amount === null ? 'Agree a price' : formatKes(s.amount)}</td>
                  <td className="py-2 pr-4">
                    <PlanBadge state={s.standing.state} />
                  </td>
                  <td className="py-2 pr-4">{formatDate(s.standing.endsAt) || '–'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Card>

      <Card>
        <h2 className="mb-4 text-lg font-semibold">Give a school time</h2>
        <CoverForm schools={data.schools} />
      </Card>

      <Card>
        <h2 className="mb-2 text-lg font-semibold">Prices</h2>
        {data.plans.map((p) => (
          <PriceForm key={p.code} plan={p} />
        ))}
      </Card>

      <Card>
        <h2 className="mb-1 text-lg font-semibold">Home lesson library</h2>
        <p className="mb-3 text-sm text-fg-muted">
          {data.familyEnabled
            ? 'Children on the Family plan choose from the ticked lessons. A lesson can be ticked once it is marked as checked.'
            : 'The Family plan is off. Check and tick lessons, then switch it on in the server settings.'}
        </p>
        <LibraryPicker />
      </Card>
    </div>
  );
}
