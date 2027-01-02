'use client';

import { useMutation } from '@tanstack/react-query';
import { Alert, Field, Select } from '@/components/ui';
import { getErrorMessage } from '@/lib/api';
import { SUPPORT_NEEDS } from '@/lib/supportNeeds';

/** Chooses a learner's support need and saves it at once. Shared by school staff and parents. */
export function SupportNeedForm({
  learnerId,
  label,
  value,
  save,
  onSaved,
}: {
  learnerId: number;
  label: string;
  value: string;
  save: (need: string) => Promise<unknown>;
  onSaved: () => Promise<unknown>;
}) {
  const change = useMutation({ mutationFn: save, onSuccess: onSaved });

  return (
    <div className="space-y-3">
      <Field
        id={`support-need-${learnerId}`}
        label={label}
        hint="This sets how the AI writes for them and how their screen starts. Settings the learner chose stay as they are."
      >
        <Select
          id={`support-need-${learnerId}`}
          value={change.isPending ? change.variables : value}
          onChange={(e) => change.mutate(e.target.value)}
          disabled={change.isPending}
        >
          {SUPPORT_NEEDS.map((need) => (
            <option key={need.value} value={need.value}>
              {need.label}
            </option>
          ))}
        </Select>
      </Field>
      {change.isError && (
        <Alert tone="error">{getErrorMessage(change.error, 'Could not save this. Please try again.')}</Alert>
      )}
      {change.isSuccess && <Alert tone="success">Saved. Their screen changes the next time they open Elekeza.</Alert>}
    </div>
  );
}
