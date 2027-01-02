'use client';

import { useCallback } from 'react';
import { useAuth } from '@/features/auth';
import { useAccessibilitySettings } from './AccessibilitySettingsProvider';
import { toSaved, type AccessibilitySettings } from './settings';
import { queueSave } from './unsavedSettings';

/** Applies a person's choice at once and saves it to their account, so it follows them to any device. */
export function useChangeSettings() {
  const { user } = useAuth();
  const { settings, applySettings } = useAccessibilitySettings();
  const userId = user?.learnerId;

  return useCallback(
    (changes: Partial<AccessibilitySettings>) => {
      applySettings(changes);
      if (userId != null) queueSave(userId, toSaved(changes, { ...settings, ...changes }));
    },
    [applySettings, settings, userId],
  );
}
