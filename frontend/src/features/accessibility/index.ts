/** Public API of the accessibility feature (settings, theme, read-aloud). */
export { AccessibilitySettingsProvider, useAccessibilitySettings } from './AccessibilitySettingsProvider';
export {
  defaultSettings,
  resolveTheme,
  themeSettings,
  type AccessibilitySettings,
  type AccessibilityBooleanKey,
  type Theme,
} from './settings';
export { useChangeSettings } from './useChangeSettings';
export { useTextToSpeech } from './useTextToSpeech';
export { ReadingGuide } from './ReadingGuide';
export {
  ROLE_PALETTES,
  DEFAULT_ROLE_PALETTE,
  rolePalette,
  isRolePalette,
  readStoredRolePalette,
  applyRolePalette,
  type RolePalette,
} from './rolePalette';
export { RolePaletteSync } from './RolePaletteSync';
export { AccountSettingsSync } from './AccountSettingsSync';
