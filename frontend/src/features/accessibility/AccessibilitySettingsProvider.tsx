'use client';

import { createContext, ReactNode, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { SETTINGS_STORAGE_KEY } from '@/lib/storageKeys';
import {
  defaultSettings,
  readDeviceSettings,
  resolveTheme,
  themeOnScreen,
  type AccessibilityBooleanKey,
  type AccessibilitySettings,
  type Theme,
} from './settings';

type AccessibilitySettingsContextType = {
  settings: AccessibilitySettings;
  theme: Theme;
  /** Changes the screen only. To keep a person's choice, use useChangeSettings. */
  applySettings: (changes: Partial<AccessibilitySettings>) => void;
};

const AccessibilitySettingsContext = createContext<AccessibilitySettingsContextType | undefined>(undefined);

/** Settings with their own rules in globals.css. */
export const BODY_CLASSES: Partial<Record<AccessibilityBooleanKey, string>> = {
  highContrast: 'a11y-high-contrast',
  readableFont: 'a11y-readable-font',
  reducedMotion: 'a11y-reduced-motion',
};

function readStoredSettings(): AccessibilitySettings {
  if (typeof window === 'undefined') return defaultSettings;
  try {
    return readDeviceSettings(localStorage.getItem(SETTINGS_STORAGE_KEY));
  } catch {
    return defaultSettings;
  }
}

/** Applies the current settings to the page and keeps a copy on the device for the next page load. */
export function AccessibilitySettingsProvider({ children }: { children: ReactNode }) {
  const [settings, setSettings] = useState<AccessibilitySettings>(readStoredSettings);
  const theme = resolveTheme(settings);

  useEffect(() => {
    try {
      localStorage.setItem(SETTINGS_STORAGE_KEY, JSON.stringify(settings));
    } catch {
      /* storage may be unavailable (private mode); settings still apply */
    }
  }, [settings]);

  useEffect(() => {
    const drawn = themeOnScreen(settings);
    document.documentElement.setAttribute('data-theme', drawn);
    document.documentElement.setAttribute('data-text-size', settings.textSize);
    document.documentElement.setAttribute('data-text-spacing', settings.textSpacing);
    document.body.classList.toggle('calm-mode', drawn === 'calm');
    for (const [key, className] of Object.entries(BODY_CLASSES)) {
      document.body.classList.toggle(className, settings[key as AccessibilityBooleanKey]);
    }
  }, [settings]);

  const applySettings = useCallback(
    (changes: Partial<AccessibilitySettings>) => setSettings((current) => ({ ...current, ...changes })),
    [],
  );
  const value = useMemo(() => ({ settings, theme, applySettings }), [settings, theme, applySettings]);

  return <AccessibilitySettingsContext.Provider value={value}>{children}</AccessibilitySettingsContext.Provider>;
}

export function useAccessibilitySettings() {
  const context = useContext(AccessibilitySettingsContext);
  if (!context) {
    throw new Error('useAccessibilitySettings must be used within AccessibilitySettingsProvider');
  }
  return context;
}
