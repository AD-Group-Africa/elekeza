import { beforeEach, describe, expect, it } from 'vitest';
import {
  ERASURE_FALLBACK_NOTE,
  ERASURE_NOTE_KEY,
  ERASURE_NOTE_TTL_MS,
  clearErasureNote,
  peekErasureNote,
  stashErasureNote,
} from './erasureHandoff';

const SERVER_NOTE = 'Identifying data removed and the account deactivated. School academic records are retained.';

beforeEach(() => {
  window.sessionStorage.clear();
});

describe('erasure note handoff', () => {
  it('preserves the server note across the redirect and consumes it once', () => {
    stashErasureNote(SERVER_NOTE, 1_000);

    expect(peekErasureNote(1_001)).toBe(SERVER_NOTE);

    clearErasureNote();
    expect(peekErasureNote(1_001)).toBeNull();
  });

  it('trims the note and falls back when no note was supplied', () => {
    stashErasureNote(`  ${SERVER_NOTE}  `, 1_000);
    expect(peekErasureNote(1_001)).toBe(SERVER_NOTE);

    stashErasureNote(undefined, 2_000);
    expect(peekErasureNote(2_001)).toBeNull();

    stashErasureNote('   ', 3_000);
    expect(peekErasureNote(3_001)).toBeNull();
    expect(ERASURE_FALLBACK_NOTE).toContain('has been erased');
  });

  it('discards a missing note instead of throwing', () => {
    expect(peekErasureNote()).toBeNull();
  });

  it.each([
    ['not json at all', 'not json at all'],
    ['a JSON primitive', '"just a string"'],
    ['an object without a note', JSON.stringify({ savedAt: 1_000 })],
    ['a note that is not a string', JSON.stringify({ note: 42, savedAt: 1_000 })],
    ['a blank note', JSON.stringify({ note: '   ', savedAt: 1_000 })],
    ['a missing timestamp', JSON.stringify({ note: SERVER_NOTE })],
  ])('discards malformed handoff data (%s)', (_label, raw) => {
    window.sessionStorage.setItem(ERASURE_NOTE_KEY, raw);

    expect(peekErasureNote(1_001)).toBeNull();
    expect(window.sessionStorage.getItem(ERASURE_NOTE_KEY)).toBeNull();
  });

  it('discards an expired or not-yet-valid handoff', () => {
    stashErasureNote(SERVER_NOTE, 1_000);
    expect(peekErasureNote(1_000 + ERASURE_NOTE_TTL_MS + 1)).toBeNull();
    expect(window.sessionStorage.getItem(ERASURE_NOTE_KEY)).toBeNull();

    stashErasureNote(SERVER_NOTE, 10_000);
    expect(peekErasureNote(9_000)).toBeNull();
  });

  it('shows the fallback on a repeated visit after the note was consumed', () => {
    stashErasureNote(SERVER_NOTE, 1_000);
    expect(peekErasureNote(1_001)).toBe(SERVER_NOTE);

    // First visit mounts and clears; a reload, or back to /login?erased=1,
    // must not replay the note, and must still explain what happened.
    clearErasureNote();
    expect(peekErasureNote(1_002)).toBeNull();
    expect(peekErasureNote(1_003)).toBeNull();
  });

  it('does not throw when storage is unavailable', () => {
    const original = Object.getOwnPropertyDescriptor(window, 'sessionStorage');
    Object.defineProperty(window, 'sessionStorage', {
      configurable: true,
      get() {
        throw new Error('blocked');
      },
    });

    try {
      expect(() => stashErasureNote(SERVER_NOTE)).not.toThrow();
      expect(peekErasureNote()).toBeNull();
      expect(() => clearErasureNote()).not.toThrow();
    } finally {
      if (original) Object.defineProperty(window, 'sessionStorage', original);
    }
  });
});
