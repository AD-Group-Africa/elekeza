'use client';

import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, Badge, Button, Card, Field, LoadingState, Select, TextInput } from '@/components/ui';
import { useAuth } from '@/features/auth';
import { getErrorMessage } from '@/lib/api';
import { adminApi, adminKeys, type LearnerConsent } from '../api';

const STATUS: Record<LearnerConsent['status'], { tone: 'success' | 'warning' | 'danger'; label: string }> = {
  GIVEN: { tone: 'success', label: 'Given' },
  MISSING: { tone: 'warning', label: 'Not given yet' },
  WITHDRAWN: { tone: 'danger', label: 'Withdrawn' },
};

function useLearnerConsents() {
  const { user } = useAuth();
  const institutionId = user?.role === 'SCHOOL_ADMIN' ? user.institutionId : undefined;
  const query = useQuery({
    queryKey: adminKeys.learnerConsents(institutionId ?? 0),
    queryFn: () => adminApi.learnerConsents(institutionId!),
    enabled: institutionId != null,
  });
  return { institutionId, query };
}

/** One line at the top of the learner list: who still cannot start. */
export function LearnerConsentSummary() {
  const { query } = useLearnerConsents();
  const waiting = (query.data ?? []).filter((row) => row.status !== 'GIVEN');
  if (waiting.length === 0) return null;
  const names = waiting.slice(0, 5).map((row) => row.learnerName);
  const more = waiting.length - names.length;
  return (
    <Alert tone="warning">
      {waiting.length} of {query.data!.length} learners do not have guardian consent: {names.join(', ')}
      {more > 0 ? ` and ${more} more` : ''}. Open a learner to record a signed form.
    </Alert>
  );
}

/** Consent status for one learner, with entry of a signed paper form. */
export default function LearnerConsentPanel({ learnerId }: { learnerId: number }) {
  const { institutionId, query } = useLearnerConsents();
  const queryClient = useQueryClient();
  const [chosenGuardian, setChosenGuardian] = useState('');
  const [reference, setReference] = useState('');
  const row = query.data?.find((r) => r.learnerId === learnerId);
  const guardianId = Number(chosenGuardian || row?.guardians[0]?.id || 0);

  const record = useMutation({
    mutationFn: (given: boolean) =>
      adminApi.recordLearnerConsent(institutionId!, learnerId, { guardianId, given, reference: reference.trim() }),
    onSuccess: async () => {
      setReference('');
      await queryClient.invalidateQueries({ queryKey: adminKeys.learnerConsents(institutionId!) });
    },
  });

  if (institutionId == null) return null;

  return (
    <Card title="Guardian consent">
      {query.isLoading ? (
        <LoadingState />
      ) : !row ? (
        <Alert tone="error">Could not load the consent status for this learner.</Alert>
      ) : (
        <div className="space-y-3">
          <p className="flex items-center gap-2 text-sm text-fg-muted">
            Status: <Badge tone={STATUS[row.status].tone}>{STATUS[row.status].label}</Badge>
          </p>
          {row.guardians.length === 0 ? (
            <p className="text-sm text-fg-muted">Link a guardian first. Only a linked guardian can give consent.</p>
          ) : (
            <form
              className="space-y-3"
              onSubmit={(e) => {
                e.preventDefault();
                record.mutate(true);
              }}
            >
              <p className="text-sm text-fg-muted">
                Guardians can agree in their own account. Use this only when you hold a signed form. The guardian is
                told.
              </p>
              <Field id={`consent-guardian-${learnerId}`} label="Guardian who signed">
                <Select
                  id={`consent-guardian-${learnerId}`}
                  value={String(guardianId)}
                  onChange={(e) => setChosenGuardian(e.target.value)}
                >
                  {row.guardians.map((g) => (
                    <option key={g.id} value={g.id}>
                      {g.name}
                    </option>
                  ))}
                </Select>
              </Field>
              <Field id={`consent-reference-${learnerId}`} label="Where the form is kept">
                <TextInput
                  id={`consent-reference-${learnerId}`}
                  value={reference}
                  onChange={(e) => setReference(e.target.value)}
                  placeholder="File A, form 14"
                  minLength={3}
                  maxLength={255}
                  required
                />
              </Field>
              <div className="flex flex-wrap gap-3">
                <Button type="submit" loading={record.isPending} data-testid="record-consent">
                  Record signed consent
                </Button>
                <Button
                  type="button"
                  variant="secondary"
                  disabled={record.isPending || reference.trim().length < 3}
                  onClick={() => record.mutate(false)}
                >
                  Record withdrawal
                </Button>
              </div>
            </form>
          )}
          {record.isError && (
            <Alert tone="error">{getErrorMessage(record.error, 'Could not save this. Please try again.')}</Alert>
          )}
          {record.isSuccess && <Alert tone="success">Saved. The status above is up to date.</Alert>}
        </div>
      )}
    </Card>
  );
}
