import { render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  ERASURE_FALLBACK_NOTE,
  ERASURE_NOTE_TTL_MS,
  stashErasureNote,
} from '@/features/privacy/erasureHandoff';
import LoginScreen from './LoginScreen';

/**
 * Component-level coverage of the erasure handoff: the privacy screen stashes
 * the server's note in sessionStorage and redirects to /login?erased=1, so the
 * rendered sign-in screen must show that note once, and fall back safely when
 * it is missing, expired or already consumed by an earlier visit.
 */

const { searchParams } = vi.hoisted(() => ({
  searchParams: { value: new URLSearchParams('erased=1') },
}));

vi.mock('next/navigation', () => ({
  useSearchParams: () => searchParams.value,
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  usePathname: () => '/login',
}));

vi.mock('../AuthProvider', () => ({
  useAuth: () => ({
    user: null,
    loading: false,
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
  }),
}));

const SERVER_NOTE = 'Identifying data removed and the account deactivated. School academic records are retained.';

beforeEach(() => {
  window.sessionStorage.clear();
  searchParams.value = new URLSearchParams('erased=1');
});

describe('LoginScreen erasure notice', () => {
  it("shows the server's own erasure note preserved across the redirect", async () => {
    stashErasureNote(SERVER_NOTE);

    render(<LoginScreen />);

    expect(await screen.findByText(SERVER_NOTE)).toBeInTheDocument();
    expect(screen.queryByText(ERASURE_FALLBACK_NOTE)).not.toBeInTheDocument();
  });

  it('shows the safe fallback when no note was handed over', async () => {
    render(<LoginScreen />);

    expect(await screen.findByText(ERASURE_FALLBACK_NOTE)).toBeInTheDocument();
    expect(screen.queryByText(SERVER_NOTE)).not.toBeInTheDocument();
  });

  it('shows the fallback instead of an expired note', async () => {
    stashErasureNote(SERVER_NOTE, Date.now() - ERASURE_NOTE_TTL_MS - 1_000);

    render(<LoginScreen />);

    expect(await screen.findByText(ERASURE_FALLBACK_NOTE)).toBeInTheDocument();
    expect(screen.queryByText(SERVER_NOTE)).not.toBeInTheDocument();
  });

  it('does not replay the note on a second visit', async () => {
    stashErasureNote(SERVER_NOTE);

    const first = render(<LoginScreen />);
    expect(await screen.findByText(SERVER_NOTE)).toBeInTheDocument();
    first.unmount();

    // Same tab, same /login?erased=1 URL — a reload or back navigation after the
    // note was consumed must not present it again as a fresh outcome.
    render(<LoginScreen />);

    expect(await screen.findByText(ERASURE_FALLBACK_NOTE)).toBeInTheDocument();
    expect(screen.queryByText(SERVER_NOTE)).not.toBeInTheDocument();
  });

  it('shows no erasure notice on a normal sign-in visit', async () => {
    searchParams.value = new URLSearchParams();
    stashErasureNote(SERVER_NOTE);

    render(<LoginScreen />);

    // Wait for the note-read effect to settle, then confirm nothing rendered.
    expect(await screen.findByRole('button', { name: 'Login' })).toBeInTheDocument();
    expect(screen.queryByText(SERVER_NOTE)).not.toBeInTheDocument();
    expect(screen.queryByText(ERASURE_FALLBACK_NOTE)).not.toBeInTheDocument();
  });
});
