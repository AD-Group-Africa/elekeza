'use client';

import { useQueryClient } from '@tanstack/react-query';
import { accessibilityKeys } from '@/features/accessibility/api';
import { billingApi } from '@/features/billing/api';
import { ReadingHelpForm } from '@/features/learners/components/ReadingHelpForm';
import { SupportNeedForm } from '@/features/learners/components/SupportNeedForm';
import { guardianKeys } from '../api';

/** A child who learns at home has no school to set this up, so the parent does. */
export function HomeSupportPanel({ childId, need }: { childId: number; need: string }) {
  const queryClient = useQueryClient();

  return (
    <section aria-labelledby="home-support" className="my-6 space-y-6 rounded-xl border border-line p-4">
      <h2 id="home-support" className="text-lg font-semibold">
        Learning support
      </h2>
      <SupportNeedForm
        learnerId={childId}
        label="What support does your child need?"
        value={need}
        save={(next) => billingApi.changeSupportNeed(childId, next)}
        onSaved={() =>
          Promise.all([
            queryClient.invalidateQueries({ queryKey: guardianKeys.ward(childId) }),
            queryClient.invalidateQueries({ queryKey: guardianKeys.wards }),
            queryClient.invalidateQueries({ queryKey: accessibilityKeys.profile(childId) }),
          ])
        }
      />
      <ReadingHelpForm learnerId={childId} />
    </section>
  );
}
