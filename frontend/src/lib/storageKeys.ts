/** Browser storage keys, kept in one place so server and client code agree. */

/** Accessibility + theme settings (useAccessibilitySettings, pre-paint theme script). */
export const SETTINGS_STORAGE_KEY = 'elekeza-settings';

/** last role colour family, so the pre-paint script can colour public pages and reloads. */
export const ROLE_PALETTE_STORAGE_KEY = 'elekeza-role-palette';

/** Settings changed here that the server does not have yet (features/accessibility/unsavedSettings). */
export const UNSAVED_SETTINGS_KEY = 'elekeza-settings-unsaved';

/** Set when a signed-in person opens the front page, so the next visit does not flash the visitors' version. */
export const HAS_SIGNED_IN_STORAGE_KEY = 'elekeza-has-signed-in';
