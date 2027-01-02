'use client';

import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, Field, LoadingState, Select, Switch } from '@/components/ui';
import { accessibilityApi, accessibilityKeys } from '@/features/accessibility/api';
import { SPACINGS, settingsFor, type SavedSettings, type TextSpacing } from '@/features/accessibility/settings';
import { getErrorMessage } from '@/lib/api';

/** The two settings a parent or teacher may change for a learner. The rest of the screen is the learner's. */
export function ReadingHelpForm({ learnerId }: { learnerId: number }) {
  const queryClient = useQueryClient();
  const queryKey = accessibilityKeys.profile(learnerId);
  const profile = useQuery({ queryKey, queryFn: () => accessibilityApi.getProfile(learnerId) });
  const save = useMutation({
    mutationFn: (change: SavedSettings) => accessibilityApi.saveProfile(learnerId, change),
    onSuccess: () => queryClient.invalidateQueries({ queryKey }),
  });

  if (profile.isLoading) return <LoadingState />;
  if (!profile.data) {
    return <Alert tone="error">Could not load the font and spacing. Please refresh to try again.</Alert>;
  }
  const now = { ...settingsFor(profile.data), ...(save.isPending ? save.variables : {}) };

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-3">
        <div>
          <p className="font-medium">Easy-read font</p>
          <p className="text-sm text-fg-muted">Letters shaped to be hard to mix up</p>
        </div>
        <Switch
          label="Easy-read font"
          checked={now.readableFont}
          disabled={save.isPending}
          onChange={(readableFont) => save.mutate({ readableFont })}
        />
      </div>
      <Field
        id={`text-spacing-${learnerId}`}
        label="Text spacing"
        hint="Space between letters, words and lines. The learner can still change the font and spacing on their own screen."
      >
        <Select
          id={`text-spacing-${learnerId}`}
          value={now.textSpacing}
          disabled={save.isPending}
          onChange={(e) => save.mutate({ textSpacing: e.target.value as TextSpacing })}
        >
          {SPACINGS.map(({ value, label }) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </Select>
      </Field>
      {save.isError && (
        <Alert tone="error">{getErrorMessage(save.error, 'Could not save this. Please try again.')}</Alert>
      )}
      {save.isSuccess && <Alert tone="success">Saved. Their screen changes the next time they open Elekeza.</Alert>}
    </div>
  );
}
