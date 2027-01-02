'use client';

import { useEffect, useState } from 'react';
import { ChevronDown, ChevronUp } from 'lucide-react';
import { PageHeader, Switch } from '@/components/ui';
import { cn } from '@/lib/cn';
import { useAuth } from '@/features/auth';
import { learnerApi } from '@/features/learner/api';
import { useAccessibilitySettings } from '../AccessibilitySettingsProvider';
import { SPACINGS, toPreferences, type AccessibilityBooleanKey, type AccessibilitySettings } from '../settings';
import { useChangeSettings } from '../useChangeSettings';

interface Row {
  key: AccessibilityBooleanKey | 'largeText' | 'textSpacing';
  label: string;
  description: string;
}

interface Category {
  title: string;
  icon: string;
  rows: Row[];
  /** These change learner pages only, so other roles do not see them. */
  learnersOnly?: boolean;
}

/** Exported for the test that checks every setting can be changed here. */
export const CATEGORIES: Category[] = [
  {
    title: 'Reading',
    icon: '👁️',
    rows: [
      { key: 'largeText', label: 'Large Text', description: 'Make everything bigger' },
      { key: 'readableFont', label: 'Easy-Read Font', description: 'Letters shaped to be hard to mix up' },
      { key: 'textSpacing', label: 'Text Spacing', description: 'Space between letters, words and lines' },
      { key: 'readingGuide', label: 'Reading Guide', description: 'A band that follows your place in the text' },
      { key: 'highContrast', label: 'High Contrast', description: 'Make words stand out more' },
    ],
  },
  {
    title: 'Appearance',
    icon: '🎨',
    rows: [
      { key: 'lightTheme', label: 'Light Theme', description: 'Warm cream background in your colours' },
      { key: 'calmMode', label: 'Calm Mode', description: 'Soft, quiet colours' },
      { key: 'reducedMotion', label: 'Keep Still', description: 'Stop things moving on the screen' },
    ],
  },
  {
    title: 'Lessons and quizzes',
    icon: '📖',
    learnersOnly: true,
    rows: [
      { key: 'readTextAloud', label: 'Listen', description: 'A button that reads lessons out loud' },
      {
        key: 'oneSectionAtATime',
        label: 'One Part at a Time',
        description: 'Show one part of a lesson, then the next',
      },
      { key: 'stepByStepLessons', label: 'Step by Step', description: 'Open lessons as numbered steps' },
      { key: 'noRush', label: 'No Rush', description: 'Quizzes wait until you press Next' },
      { key: 'rewards', label: 'Rewards', description: 'Points, badges, streaks and a small daily goal' },
    ],
  },
  {
    title: 'Focus',
    icon: '🎯',
    learnersOnly: true,
    rows: [
      { key: 'fewerChoices', label: 'Fewer Choices', description: 'A shorter menu and fewer buttons' },
      { key: 'breakReminders', label: 'Break Reminders', description: 'Suggest a short rest every 15 minutes' },
    ],
  },
];

/** Settings apply at once and are saved to the account, so they follow the person to any device. */
export default function AccessibilitySettingsScreen() {
  const { settings } = useAccessibilitySettings();
  const change = useChangeSettings();
  const { user } = useAuth();
  const isLearner = user?.role === 'STUDENT';
  const [mounted, setMounted] = useState(false);
  const [expanded, setExpanded] = useState<Record<string, boolean>>({});

  // Settings come from localStorage, which the server cannot see: render the
  // toggles only after mount so they never flash the wrong state.
  useEffect(() => {
    queueMicrotask(() => setMounted(true));
  }, []);

  const isOn = (key: Exclude<Row['key'], 'textSpacing'>) =>
    key === 'largeText' ? settings.textSize === 'large' : settings[key];

  const toggle = (key: Exclude<Row['key'], 'textSpacing'>) => {
    const changes: Partial<AccessibilitySettings> =
      key === 'largeText' ? { textSize: isOn(key) ? 'medium' : 'large' } : { [key]: !settings[key] };
    change(changes);
    if (isLearner) {
      for (const [name, value] of toPreferences(changes)) {
        learnerApi.setPreference(name, value).catch(() => undefined);
      }
    }
  };

  return (
    <div className="mx-auto max-w-3xl space-y-4" aria-busy={!mounted}>
      <PageHeader title="Accessibility Settings" description="Changes apply at once and are saved to your account." />
      {!mounted ? (
        <p className="text-purple-300" aria-live="polite">
          Loading your settings…
        </p>
      ) : (
        CATEGORIES.filter((category) => isLearner || !category.learnersOnly).map((category) => {
          const open = Boolean(expanded[category.title]);
          const panelId = `settings-${category.title.replace(/\W+/g, '-').toLowerCase()}`;
          return (
            <div key={category.title} className="glass-card p-4">
              <button
                type="button"
                onClick={() => setExpanded((prev) => ({ ...prev, [category.title]: !open }))}
                aria-expanded={open}
                aria-controls={panelId}
                className="flex w-full items-center justify-between text-left"
              >
                <h2 className="text-lg font-semibold text-purple-200">
                  {category.icon} {category.title}
                </h2>
                {open ? (
                  <ChevronUp size={20} className="text-purple-300" aria-hidden="true" />
                ) : (
                  <ChevronDown size={20} className="text-purple-300" aria-hidden="true" />
                )}
              </button>
              {open && (
                <div id={panelId} className="mt-3 space-y-3">
                  {category.rows.map((row) => (
                    <div
                      key={row.key}
                      className="flex flex-wrap items-center justify-between gap-2 border-b border-purple-300/10 py-2"
                    >
                      <div className="flex-1">
                        <p className="font-medium text-purple-200">{row.label}</p>
                        <p className="text-xs text-purple-400">{row.description}</p>
                      </div>
                      {row.key === 'textSpacing' ? (
                        <div role="group" aria-label={row.label} className="flex gap-2">
                          {SPACINGS.map(({ value, label }) => (
                            <button
                              key={value}
                              type="button"
                              aria-pressed={settings.textSpacing === value}
                              onClick={() => change({ textSpacing: value })}
                              className={cn(
                                'rounded-lg border px-3 py-2 text-sm transition',
                                settings.textSpacing === value
                                  ? 'border-purple-400 bg-purple-600 text-white'
                                  : 'border-purple-300/20 text-purple-200 hover:bg-white/10',
                              )}
                            >
                              {label}
                            </button>
                          ))}
                        </div>
                      ) : (
                        <Switch
                          label={row.label}
                          checked={isOn(row.key)}
                          onChange={() => toggle(row.key as Exclude<Row['key'], 'textSpacing'>)}
                        />
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>
          );
        })
      )}
    </div>
  );
}
