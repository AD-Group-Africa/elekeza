/**
 * One-shot handoff of the server's erasure note from the privacy screen to the
 * sign-in screen.
 *
 * Erasure deactivates the account and deletes its refresh tokens, so any
 * request still in flight answers 401 and the API client reloads /login,
 * losing anything held only in the screen's React state. The note therefore
 * has to survive exactly one full page load. It is server-authored text, not
 * personal data, and is kept in same-origin sessionStorage (never in the URL)
 * with a short lifetime so a stale note from an earlier tab is not shown as if
 * it were this attempt's outcome.
 *
 * The note is read with `peek` and removed with `clear`, so React Strict Mode's
 * double-invoked state initializer cannot consume it before the page renders it.
 */

/** Where the handoff lives. Scoped to this origin and this tab. */
export const ERASURE_NOTE_KEY = 'elekeza:erasure-note';

/** A note older than this is not shown; the login screen falls back instead. */
export const ERASURE_NOTE_TTL_MS = 5 * 60 * 1000;

/**
 * Shown when no usable note survived (direct visit, refresh, back navigation or
 * an older/partial server response). Deliberately does not claim a count.
 */
export const ERASURE_FALLBACK_NOTE =
  'Your account has been erased and you have been signed out. Your name, email, phone and password were removed; ' +
  'school records are kept without your identifying details. Signing in with the previous details is no longer ' +
  'possible.';

interface StoredNote {
  note: string;
  savedAt: number;
}

/** sessionStorage, or null when the browser blocks it (private mode, quota, SSR). */
function storage(): Storage | null {
  try {
    if (typeof window === 'undefined') return null;
    return window.sessionStorage;
  } catch {
    return null;
  }
}

function remove(target: Storage | null): void {
  try {
    target?.removeItem(ERASURE_NOTE_KEY);
  } catch {
    // Nothing to recover: the note simply will not survive the navigation.
  }
}

/**
 * Preserve the server's note for the next page load. A blank or missing note is
 * treated as "no handoff" and clears any older one. Never throws.
 */
export function stashErasureNote(note: string | null | undefined, now: number = Date.now()): void {
  const target = storage();
  if (!target) return;

  const text = typeof note === 'string' ? note.trim() : '';
  if (!text) {
    remove(target);
    return;
  }

  const value: StoredNote = { note: text, savedAt: now };
  try {
    target.setItem(ERASURE_NOTE_KEY, JSON.stringify(value));
  } catch {
    // Quota or a blocked storage area: the login screen will show its fallback.
  }
}

/**
 * Read the preserved note without consuming it. Missing, malformed, wrongly
 * shaped, blank and expired values all return null; unusable values are also
 * removed so they cannot linger.
 */
export function peekErasureNote(now: number = Date.now()): string | null {
  const target = storage();
  if (!target) return null;

  let raw: string | null;
  try {
    raw = target.getItem(ERASURE_NOTE_KEY);
  } catch {
    return null;
  }
  if (!raw) return null;

  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    remove(target);
    return null;
  }

  if (typeof parsed !== 'object' || parsed === null) {
    remove(target);
    return null;
  }

  const { note, savedAt } = parsed as Partial<StoredNote>;
  if (typeof note !== 'string' || !note.trim() || typeof savedAt !== 'number' || !Number.isFinite(savedAt)) {
    remove(target);
    return null;
  }

  const age = now - savedAt;
  if (age < 0 || age > ERASURE_NOTE_TTL_MS) {
    remove(target);
    return null;
  }

  return note.trim();
}

/** Consume the handoff so a refresh, or navigating back, shows the fallback. */
export function clearErasureNote(): void {
  remove(storage());
}
