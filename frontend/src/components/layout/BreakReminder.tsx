'use client';

import { useEffect, useRef, useState } from 'react';
import { usePathname } from 'next/navigation';
import { Button } from '@/components/ui';
import { useAccessibilitySettings } from '@/features/accessibility';

export const BREAK_AFTER_MS = 15 * 60 * 1000;
const CHECK_EVERY_MS = 15_000;

/** Quizzes and exams are never interrupted; the reminder waits until they are over. */
const isBusy = (pathname: string) => /^\/(quiz|exam)(\/|$)/.test(pathname);

/** A quiet suggestion to rest after 15 minutes. It covers nothing and blocks nothing. */
export function BreakReminder() {
  const { settings } = useAccessibilitySettings();
  const pathname = usePathname() || '/';
  const [due, setDue] = useState(false);
  const startedAt = useRef(0);

  useEffect(() => {
    if (!settings.breakReminders) return;
    startedAt.current = Date.now();
    const timer = setInterval(() => {
      if (Date.now() - startedAt.current >= BREAK_AFTER_MS) setDue(true);
    }, CHECK_EVERY_MS);
    return () => clearInterval(timer);
  }, [settings.breakReminders]);

  const showing = settings.breakReminders && due && !isBusy(pathname);
  return (
    // aria-live rather than role="status": pages have their own status messages.
    <div aria-live="polite">
      {showing && (
        <div
          className="glass-card mb-4 flex flex-wrap items-center justify-between gap-3 p-4"
          data-testid="break-reminder"
        >
          <p className="text-purple-100">Time for a short break? Stand up, stretch or drink some water.</p>
          <Button
            variant="secondary"
            size="sm"
            onClick={() => {
              startedAt.current = Date.now();
              setDue(false);
            }}
          >
            OK
          </Button>
        </div>
      )}
    </div>
  );
}
