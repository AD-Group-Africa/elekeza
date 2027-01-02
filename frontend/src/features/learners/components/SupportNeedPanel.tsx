'use client';

import { useQueryClient } from '@tanstack/react-query';
import { Alert, Card, LoadingState } from '@/components/ui';
import { accessibilityKeys } from '@/features/accessibility/api';
import { teacherApi, teacherKeys, useStudents } from '@/features/teacher/api';
import { SupportNeedForm } from './SupportNeedForm';

/** Lets staff record or correct what support a learner needs. */
export function SupportNeedPanel({ learnerId }: { learnerId: number }) {
  const queryClient = useQueryClient();
  const students = useStudents();
  const learner = students.data?.find((s) => s.id === learnerId);

  return (
    <Card title="Support need">
      {students.isLoading ? (
        <LoadingState />
      ) : !learner ? (
        <Alert tone="error">Could not load this learner&apos;s support need. Please refresh to try again.</Alert>
      ) : (
        <SupportNeedForm
          learnerId={learnerId}
          label="What support does this learner need?"
          value={learner.sneType || 'NONE'}
          save={(need) => teacherApi.changeSupportNeed(learnerId, need)}
          onSaved={() =>
            Promise.all([
              queryClient.invalidateQueries({ queryKey: teacherKeys.students }),
              queryClient.invalidateQueries({ queryKey: accessibilityKeys.profile(learnerId) }),
            ])
          }
        />
      )}
    </Card>
  );
}
