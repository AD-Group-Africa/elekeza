'use client';

import { useMutation } from '@tanstack/react-query';
import { Alert, Button, Card } from '@/components/ui';
import { useAuth } from '@/features/auth';
import { getErrorMessage } from '@/lib/api';
import { adminApi } from '../api';
import { TemporaryPasswordNotice, confirmTemporaryPassword } from './TemporaryPasswordNotice';

/** Lets a school admin help a learner who forgot their password and has no email. */
export default function LearnerPasswordPanel({ learnerId, learnerName }: { learnerId: number; learnerName: string }) {
  const institutionId = useAuth().user?.institutionId;
  const issue = useMutation({
    mutationFn: () => adminApi.issueTemporaryPassword(institutionId!, learnerId),
  });

  if (institutionId == null) return null;

  return (
    <Card title="Sign-in help">
      <p className="mb-3 text-sm text-purple-300">
        If this learner forgot their password, give them a new temporary one.
      </p>
      <Button
        variant="secondary"
        loading={issue.isPending}
        onClick={() => {
          if (confirmTemporaryPassword(learnerName)) issue.mutate();
        }}
        data-testid="learner-temporary-password"
      >
        New temporary password
      </Button>
      <div className="mt-3">
        {issue.isError && (
          <Alert tone="error">
            {getErrorMessage(issue.error, 'Could not create a new password. Please try again.')}
          </Alert>
        )}
        {issue.data && <TemporaryPasswordNotice issued={issue.data} />}
      </div>
    </Card>
  );
}
