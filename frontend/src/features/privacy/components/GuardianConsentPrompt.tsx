'use client';

import { useQuery } from '@tanstack/react-query';
import { Alert, ButtonLink } from '@/components/ui';
import type { Ward } from '@/features/guardian/api';
import { privacyApi, privacyKeys } from '../api';

/** Reminds a guardian about children they have not given consent for. */
export function GuardianConsentPrompt({ wards }: { wards: Ward[] }) {
  const active = useQuery({ queryKey: privacyKeys.active, queryFn: privacyApi.active });
  if (!active.data) return null;

  const agreed = new Set(
    active.data.filter((r) => r.type === 'LEARNER_DATA_PROCESSING' && !r.withdrawnAt).map((r) => r.subjectUserId),
  );
  const waiting = wards.filter((ward) => !agreed.has(Number(ward.id)));
  if (waiting.length === 0) return null;

  return (
    <Alert tone="warning">
      <p data-testid="consent-prompt">
        You have not given consent for {waiting.map((w) => w.name || `Learner ${w.id}`).join(', ')}. A child cannot use
        Elekeza until a parent or guardian agrees.
      </p>
      <div className="mt-3">
        <ButtonLink href="/privacy">Read and decide</ButtonLink>
      </div>
    </Alert>
  );
}
