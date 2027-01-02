import { UNSAVED_SETTINGS_KEY } from '@/lib/storageKeys';
import { accessibilityApi } from './api';
import type { SavedSettings } from './settings';

/**
 * Settings changed on this device that the server does not have yet. They are
 * kept in the browser, so a reload or lost connection does not undo a choice.
 */

const SAVE_DELAY_MS = 800;
let timer: ReturnType<typeof setTimeout> | undefined;

interface Unsaved {
  userId: number;
  values: SavedSettings;
}

export function readUnsaved(userId: number): SavedSettings {
  try {
    const stored = JSON.parse(localStorage.getItem(UNSAVED_SETTINGS_KEY) ?? 'null') as Unsaved | null;
    return stored?.userId === userId ? stored.values : {};
  } catch {
    return {};
  }
}

function write(userId: number, values: SavedSettings) {
  try {
    if (Object.keys(values).length === 0) localStorage.removeItem(UNSAVED_SETTINGS_KEY);
    else localStorage.setItem(UNSAVED_SETTINGS_KEY, JSON.stringify({ userId, values }));
  } catch {
    /* storage unavailable */
  }
}

/** Sends whatever is waiting. On failure it stays waiting for the next change or sign-in. */
export async function saveUnsaved(userId: number, values = readUnsaved(userId)) {
  if (Object.keys(values).length === 0) return;
  try {
    await accessibilityApi.saveProfile(userId, values);
  } catch {
    return;
  }
  // Keep anything that changed again while this was being sent.
  const now = readUnsaved(userId) as Record<string, unknown>;
  const sent = values as Record<string, unknown>;
  write(userId, Object.fromEntries(Object.entries(now).filter(([key, value]) => sent[key] !== value)) as SavedSettings);
}

export function queueSave(userId: number, changes: SavedSettings) {
  const values = { ...readUnsaved(userId), ...changes };
  write(userId, values);
  clearTimeout(timer);
  timer = setTimeout(() => void saveUnsaved(userId, values), SAVE_DELAY_MS);
}
