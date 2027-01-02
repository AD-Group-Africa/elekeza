import { act, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { BREAK_AFTER_MS, BreakReminder } from './BreakReminder';

const state = vi.hoisted(() => ({ on: true, path: '/student-home' }));
vi.mock('next/navigation', () => ({ usePathname: () => state.path }));
vi.mock('@/features/accessibility', () => ({
  useAccessibilitySettings: () => ({ settings: { breakReminders: state.on } }),
}));

beforeEach(() => {
  vi.useFakeTimers();
  Object.assign(state, { on: true, path: '/student-home' });
});
afterEach(() => vi.useRealTimers());

const wait = () => act(() => vi.advanceTimersByTime(BREAK_AFTER_MS + 20_000));
const shown = () => screen.queryByTestId('break-reminder') !== null;

it('appears after 15 minutes and starts again after OK', () => {
  render(<BreakReminder />);
  expect(shown()).toBe(false);
  wait();
  expect(shown()).toBe(true);
  fireEvent.click(screen.getByRole('button', { name: 'OK' }));
  expect(shown()).toBe(false);
  wait();
  expect(shown()).toBe(true);
});

it('waits until a quiz is over', () => {
  state.path = '/quiz/5';
  const view = render(<BreakReminder />);
  wait();
  expect(shown()).toBe(false);
  state.path = '/student-home';
  view.rerender(<BreakReminder />);
  expect(shown()).toBe(true);
});

it('stays away when the setting is off', () => {
  state.on = false;
  render(<BreakReminder />);
  wait();
  expect(shown()).toBe(false);
});
