import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';
import {
  STARTING_SETTINGS,
  defaultSettings,
  fromPreferences,
  fromSaved,
  readDeviceSettings,
  settingsFor,
  themeOnScreen,
  toPreferences,
  toSaved,
} from './settings';

describe('settingsFor', () => {
  it('starts each support style with its own settings', () => {
    expect(settingsFor({ supportStyle: 'standard' })).toEqual(defaultSettings);
    expect(settingsFor({ supportStyle: 'clear_text' })).toMatchObject({
      readableFont: true,
      textSpacing: 'wide',
      readTextAloud: true,
    });
    expect(settingsFor({ supportStyle: 'clear_text', saved: { textSpacing: 'normal' } }).textSpacing).toBe('normal');
    const all = Object.keys(STARTING_SETTINGS).map((supportStyle) => JSON.stringify(settingsFor({ supportStyle })));
    expect(new Set(all).size).toBe(5);
  });

  it('lets every choice of the learner win over the starting settings', () => {
    const result = settingsFor({
      supportStyle: 'small_steps',
      preferences: { textSize: { value: 'MEDIUM', source: 'EXPLICIT' } },
      saved: { fewerChoices: false },
    });
    expect(result).toMatchObject({ textSize: 'medium', fewerChoices: false, oneSectionAtATime: true });
  });

  it('shows rewards to everyone except where surprises can upset, and lets the learner turn them on', () => {
    expect(settingsFor({ supportStyle: 'quick_start' }).rewards).toBe(true);
    expect(settingsFor({ supportStyle: 'literal' }).rewards).toBe(false);
    expect(settingsFor({ supportStyle: 'literal', saved: { rewards: true } }).rewards).toBe(true);
  });

  it('ignores "How I learn" values that nobody chose', () => {
    const preferences = {
      textSize: { value: 'MEDIUM', source: 'SYSTEM' },
      readAloud: { value: 'false', source: 'SYSTEM' },
    };
    expect(settingsFor({ supportStyle: 'small_steps', preferences })).toMatchObject({
      textSize: 'large',
      readTextAloud: true,
    });
  });

  it('keeps a change that has not reached the server yet', () => {
    expect(settingsFor({ saved: { theme: 'light' }, unsaved: { theme: 'dark' } }).lightTheme).toBe(false);
  });
});

it('draws high contrast on dark surfaces, whatever the theme', () => {
  expect(themeOnScreen({ ...defaultSettings, highContrast: true })).toBe('dark');
  expect(themeOnScreen({ ...defaultSettings, calmMode: true })).toBe('calm');
});

describe('saving', () => {
  it('sends only what changed, and reads it back the same', () => {
    const changes = {
      calmMode: true,
      highContrast: true,
      readTextAloud: true,
      textSize: 'large' as const,
      noRush: true,
      textSpacing: 'wider' as const,
    };
    const saved = toSaved(changes, { ...defaultSettings, ...changes });
    expect(saved).toEqual({
      theme: 'calm',
      highContrastFocus: true,
      ttsEnabled: true,
      textSize: 'large',
      noRush: true,
      textSpacing: 'wider',
    });
    expect(fromSaved(saved)).toEqual(changes);
  });

  it('agrees with "How I learn" in both directions', () => {
    const changes = { textSize: 'large' as const, highContrast: true, readTextAloud: false, stepByStepLessons: true };
    const preferences = Object.fromEntries(
      toPreferences(changes).map(([key, value]) => [key, { value, source: 'EXPLICIT' }]),
    );
    expect(fromPreferences(preferences)).toEqual(changes);
  });
});

it('upgrades settings that older versions kept on the device', () => {
  const old = JSON.stringify({
    largeText: true,
    dyslexiaSupport: true,
    textToSpeech: true,
    calmMode: true,
    voiceCommands: true,
  });
  expect(readDeviceSettings(old)).toEqual({
    ...defaultSettings,
    textSize: 'large',
    readableFont: true,
    readTextAloud: true,
    calmMode: true,
  });
  expect(readDeviceSettings('not json')).toEqual(defaultSettings);
});

it('every setting is used outside the settings code, or has a rule in globals.css', () => {
  const read = (path: string) => readFileSync(join(process.cwd(), 'src', path), 'utf8');
  const css = read('app/globals.css');
  for (const name of [
    'a11y-high-contrast',
    'a11y-readable-font',
    'a11y-reduced-motion',
    'data-text-size',
    'data-text-spacing',
  ]) {
    expect(css).toContain(name);
  }
  const usedIn: Record<string, string> = {
    readTextAloud: 'features/lessons/components/LessonSection.tsx',
    oneSectionAtATime: 'features/lessons/screens/LessonScreen.tsx',
    stepByStepLessons: 'features/lessons/screens/LessonScreen.tsx',
    noRush: 'features/quiz/screens/QuizScreen.tsx',
    fewerChoices: 'components/layout/SidebarNav.tsx',
    breakReminders: 'components/layout/BreakReminder.tsx',
    readingGuide: 'features/accessibility/ReadingGuide.tsx',
    rewards: 'features/learner/screens/LearnerHomeScreen.tsx',
  };
  for (const [setting, file] of Object.entries(usedIn)) expect(read(file)).toContain(`settings.${setting}`);
  const styled = ['lightTheme', 'calmMode', 'textSize', 'textSpacing', 'highContrast', 'readableFont', 'reducedMotion'];
  expect([...Object.keys(usedIn), ...styled].sort()).toEqual(Object.keys(defaultSettings).sort());
});
