/**
 * What a person can change about how Elekeza looks and behaves, and how the
 * starting values are chosen. No React here, so every rule can be tested.
 *
 * Add a setting only together with the code that makes it work.
 */

export type Theme = 'dark' | 'light' | 'calm';
export type TextSize = 'small' | 'medium' | 'large';
export type TextSpacing = 'normal' | 'wide' | 'wider';
export const SPACINGS: { value: TextSpacing; label: string }[] = [
  { value: 'normal', label: 'Normal' },
  { value: 'wide', label: 'Wide' },
  { value: 'wider', label: 'Wider' },
];

export interface AccessibilitySettings {
  lightTheme: boolean;
  calmMode: boolean;
  highContrast: boolean;
  textSize: TextSize;
  /** Space between letters, words and lines. */
  textSpacing: TextSpacing;
  /** The dyslexia-friendly font. */
  readableFont: boolean;
  readingGuide: boolean;
  /** Listen buttons in lessons. */
  readTextAloud: boolean;
  /** No animation. */
  reducedMotion: boolean;
  /** Lessons open one section at a time. */
  oneSectionAtATime: boolean;
  /** Lessons open in their step-by-step version. */
  stepByStepLessons: boolean;
  /** Shorter menus and fewer buttons. */
  fewerChoices: boolean;
  breakReminders: boolean;
  /** Quizzes wait for "Next" instead of moving on by themselves. */
  noRush: boolean;
  /** Points, levels, badges, streaks, the daily goal and celebrations. Progress counts either way. */
  rewards: boolean;
}

export type AccessibilityBooleanKey = {
  [K in keyof AccessibilitySettings]: AccessibilitySettings[K] extends boolean ? K : never;
}[keyof AccessibilitySettings];

export const defaultSettings: AccessibilitySettings = {
  lightTheme: true,
  calmMode: false,
  highContrast: false,
  textSize: 'medium',
  textSpacing: 'normal',
  readableFont: false,
  readingGuide: false,
  readTextAloud: false,
  reducedMotion: false,
  oneSectionAtATime: false,
  stepByStepLessons: false,
  fewerChoices: false,
  breakReminders: false,
  noRush: false,
  rewards: true,
};

/** Theme precedence: Calm > Light (default) > Dark. */
export function resolveTheme(s: Pick<AccessibilitySettings, 'calmMode' | 'lightTheme'>): Theme {
  if (s.calmMode) return 'calm';
  if (s.lightTheme) return 'light';
  return 'dark';
}

/** The theme to draw. High contrast has white text, so it needs the dark surfaces under it. */
export function themeOnScreen(s: Pick<AccessibilitySettings, 'calmMode' | 'lightTheme' | 'highContrast'>): Theme {
  return s.highContrast ? 'dark' : resolveTheme(s);
}

/**
 * the settings that produce `theme` (the inverse of resolveTheme), or null for
 * an unknown value. calm leaves lightTheme alone so turning calm off later
 * returns the user to the mode they had underneath.
 */
export function themeSettings(theme: unknown): Partial<Pick<AccessibilitySettings, 'calmMode' | 'lightTheme'>> | null {
  if (theme === 'calm') return { calmMode: true };
  if (theme === 'light') return { calmMode: false, lightTheme: true };
  if (theme === 'dark') return { calmMode: false, lightTheme: false };
  return null;
}

/**
 * Starting settings for each support style. The learner can change every one.
 * To be reviewed by a special-needs teacher: people with the same need differ.
 */
export const STARTING_SETTINGS: Record<string, Partial<AccessibilitySettings>> = {
  clear_text: { readableFont: true, textSpacing: 'wide', readTextAloud: true },
  quick_start: { oneSectionAtATime: true, fewerChoices: true, breakReminders: true },
  literal: { calmMode: true, reducedMotion: true, noRush: true, rewards: false },
  small_steps: { textSize: 'large', oneSectionAtATime: true, readTextAloud: true, fewerChoices: true, noRush: true },
  worked_steps: { stepByStepLessons: true, noRush: true },
};

/** Settings as the server stores them. Most names match; the first three differ. */
export type SavedSettings = Partial<
  Omit<AccessibilitySettings, 'lightTheme' | 'calmMode' | 'highContrast' | 'readTextAloud'> & {
    theme: Theme;
    highContrastFocus: boolean;
    ttsEnabled: boolean;
  }
>;

const SAME_NAME = [
  'textSize',
  'textSpacing',
  'readableFont',
  'readingGuide',
  'reducedMotion',
  'oneSectionAtATime',
  'stepByStepLessons',
  'fewerChoices',
  'breakReminders',
  'noRush',
  'rewards',
] as const;

/** Only the changed settings, so everything untouched keeps following the starting settings. */
export function toSaved(changes: Partial<AccessibilitySettings>, all: AccessibilitySettings): SavedSettings {
  const saved: Record<string, unknown> = {};
  for (const key of SAME_NAME) if (key in changes) saved[key] = changes[key];
  if ('lightTheme' in changes || 'calmMode' in changes) saved.theme = resolveTheme(all);
  if ('highContrast' in changes) saved.highContrastFocus = changes.highContrast;
  if ('readTextAloud' in changes) saved.ttsEnabled = changes.readTextAloud;
  return saved as SavedSettings;
}

export function fromSaved(saved: SavedSettings): Partial<AccessibilitySettings> {
  const settings: Record<string, unknown> = {};
  for (const key of SAME_NAME) if (saved[key] !== undefined) settings[key] = saved[key];
  Object.assign(settings, themeSettings(saved.theme));
  if (saved.highContrastFocus !== undefined) settings.highContrast = saved.highContrastFocus;
  if (saved.ttsEnabled !== undefined) settings.readTextAloud = saved.ttsEnabled;
  return settings as Partial<AccessibilitySettings>;
}

type Preferences = Record<string, { value: string; source: string } | undefined>;

/** "How I learn" choices that are also settings. System defaults are nobody's choice, so they are left out. */
export function fromPreferences(preferences: Preferences): Partial<AccessibilitySettings> {
  const chosen = (key: string) => (preferences[key]?.source === 'SYSTEM' ? undefined : preferences[key]?.value);
  const settings: Partial<AccessibilitySettings> = {};
  const size = chosen('textSize')?.toLowerCase();
  if (size === 'small' || size === 'medium' || size === 'large') settings.textSize = size;
  const contrast = chosen('contrast');
  if (contrast) settings.highContrast = contrast === 'HIGH';
  const readAloud = chosen('readAloud');
  if (readAloud) settings.readTextAloud = readAloud === 'true';
  const style = chosen('explanationStyle');
  if (style) settings.stepByStepLessons = style === 'STEP_BY_STEP';
  return settings;
}

/** The "How I learn" values that match changed settings, so both pages always agree. */
export function toPreferences(changes: Partial<AccessibilitySettings>): Array<[key: string, value: string]> {
  const out: Array<[string, string]> = [];
  if (changes.textSize) out.push(['textSize', changes.textSize.toUpperCase()]);
  if (changes.highContrast !== undefined) out.push(['contrast', changes.highContrast ? 'HIGH' : 'STANDARD']);
  if (changes.readTextAloud !== undefined) out.push(['readAloud', String(changes.readTextAloud)]);
  if (changes.stepByStepLessons !== undefined)
    out.push(['explanationStyle', changes.stepByStepLessons ? 'STEP_BY_STEP' : 'CONCISE']);
  return out;
}

/** Later sources win: standard < support style < "How I learn" < saved settings < not saved yet. */
export function settingsFor(account: {
  supportStyle?: string;
  preferences?: Preferences;
  saved?: SavedSettings;
  unsaved?: SavedSettings;
}): AccessibilitySettings {
  return {
    ...defaultSettings,
    ...STARTING_SETTINGS[account.supportStyle ?? ''],
    ...fromPreferences(account.preferences ?? {}),
    ...fromSaved(account.saved ?? {}),
    ...fromSaved(account.unsaved ?? {}),
  };
}

/** Settings kept on this device, upgrading names that older versions wrote. */
export function readDeviceSettings(raw: string | null): AccessibilitySettings {
  if (!raw) return defaultSettings;
  try {
    const stored = JSON.parse(raw) as Record<string, unknown>;
    const merged: Record<string, unknown> = { ...defaultSettings };
    for (const key of Object.keys(defaultSettings)) if (key in stored) merged[key] = stored[key];
    if (stored.largeText === true) merged.textSize = 'large';
    if (stored.readAloud === true || stored.textToSpeech === true) merged.readTextAloud = true;
    if (stored.dyslexiaFont === true || stored.dyslexiaSupport === true || stored.fontFamily === 'dyslexiaFriendly')
      merged.readableFont = true;
    return merged as unknown as AccessibilitySettings;
  } catch {
    return defaultSettings;
  }
}
