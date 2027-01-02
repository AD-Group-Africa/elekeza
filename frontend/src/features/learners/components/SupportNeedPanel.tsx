'use client';

import { useMutation, useQueryClient } from '@tanstack/react-query';
import { Alert, Card, Field, LoadingState, Select } from '@/components/ui';
import { getErrorMessage } from '@/lib/api';
import { SUPPORT_NEEDS } from '@/lib/supportNeeds';
import { teacherApi, teacherKeys, useStudents } from '@/features/teacher/api';

/** Lets staff record or correct what support a learner needs. */
export function SupportNeedPanel({ learnerId }: { learnerId: number }) {
  const queryClient = useQueryClient();
  const students = useStudents();
  const learner = students.data?.find((s) => s.id === learnerId);
  const save = useMutation({
    mutationFn: (need: string) => teacherApi.changeSupportNeed(learnerId, need),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: teacherKeys.students }),
  });

  return (
    <Card title="Support need">
      {students.isLoading ? (
        <LoadingState />
      ) : !learner ? (
        <Alert tone="error">Could not load this learner&apos;s support need. Please refresh to try again.</Alert>
      ) : (
        <div className="space-y-3">
          <Field
            id={`support-need-${learnerId}`}
            label="What support does this learner need?"
            hint="This sets how the AI writes for them and how their screen starts. Settings the learner chose stay as they are."
          >
            <Select
              id={`support-need-${learnerId}`}
              value={save.isPending ? save.variables : learner.sneType || 'NONE'}
              onChange={(e) => save.mutate(e.target.value)}
              disabled={save.isPending}
            >
              {SUPPORT_NEEDS.map((need) => (
                <option key={need.value} value={need.value}>
                  {need.label}
                </option>
              ))}
            </Select>
          </Field>
          {save.isError && (
            <Alert tone="error">{getErrorMessage(save.error, 'Could not save this. Please try again.')}</Alert>
          )}
          {save.isSuccess && (
            <Alert tone="success">Saved. The learner&apos;s screen changes the next time they open Elekeza.</Alert>
          )}
        </div>
      )}
    </Card>
  );
}
