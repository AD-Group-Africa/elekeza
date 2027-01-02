'use client';

import { useEffect } from 'react';
import { useAuth } from '@/features/auth';
import { learnerApi } from '@/features/learner/api';
import { useAccessibilitySettings } from './AccessibilitySettingsProvider';
import { accessibilityApi } from './api';
import { settingsFor } from './settings';
import { readUnsaved, saveUnsaved } from './unsavedSettings';

/**
 * On sign-in, sets the screen up for this person: their support style's
 * starting settings, then everything they chose. It replaces what the last
 * person on a shared tablet had. If the account cannot be reached, the device
 * keeps its current settings.
 */
export function AccountSettingsSync() {
  const { user, loading } = useAuth();
  const { applySettings } = useAccessibilitySettings();
  const userId = loading ? undefined : user?.learnerId;
  const isLearner = user?.role === 'STUDENT';
  // With either of these the server refuses other requests; the sync runs once they clear.
  const blocked = Boolean(user?.mustChangePassword || user?.guardianConsentRequired);

  useEffect(() => {
    if (userId == null || blocked) return;
    let cancelled = false;
    Promise.all([
      accessibilityApi.getProfile(userId),
      isLearner ? learnerApi.preferences().catch(() => ({})) : Promise.resolve({}),
    ])
      .then(([{ saved, supportStyle }, preferences]) => {
        if (cancelled) return;
        applySettings(settingsFor({ supportStyle, preferences, saved, unsaved: readUnsaved(userId) }));
        void saveUnsaved(userId);
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, [userId, isLearner, blocked, applySettings]);

  return null;
}
