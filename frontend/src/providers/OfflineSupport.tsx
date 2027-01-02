'use client';

import { useEffect } from 'react';
import { usePathname } from 'next/navigation';
import { useAuth } from '@/features/auth';
import { authApi } from '@/features/auth/api';

const SAVE_AFTER_MS = 2_000;
// The development server rebuilds its files all the time, so copies would be wrong there.
const enabled = () => process.env.NODE_ENV === 'production' && 'serviceWorker' in navigator;

/** Turns on offline support and saves each learner page that is opened (public/sw.js). */
export function OfflineSupport() {
  const { user } = useAuth();
  const pathname = usePathname();
  const isLearner = user?.role === 'STUDENT';
  const learnerId = isLearner ? user.learnerId : undefined;

  useEffect(() => {
    if (enabled()) void navigator.serviceWorker.register('/sw.js', { updateViaCache: 'none' }).catch(() => undefined);
  }, []);

  // Signing in answers "who is this?" by itself, so ask once more here. Without
  // a saved answer the app would show the sign-in page when there is no internet.
  useEffect(() => {
    if (learnerId === undefined || !enabled()) return;
    void navigator.serviceWorker.ready.then(() => authApi.me()).catch(() => undefined);
  }, [learnerId]);

  useEffect(() => {
    if (!isLearner || !enabled()) return;
    const timer = setTimeout(() => {
      if (!navigator.onLine) return;
      const files = performance
        .getEntriesByType('resource')
        .map((entry) => new URL(entry.name))
        .filter((url) => url.origin === window.location.origin && url.pathname.startsWith('/_next/static/'))
        .map((url) => url.pathname);
      // the practice quiz comes straight after the lesson, so it is saved with it
      const paths = pathname.startsWith('/lesson/') ? [pathname, pathname.replace('/lesson/', '/quiz/')] : [pathname];
      void navigator.serviceWorker.ready.then((ready) => {
        for (const path of paths) ready.active?.postMessage({ type: 'save-page', path, files: [...new Set(files)] });
      });
    }, SAVE_AFTER_MS);
    return () => clearTimeout(timer);
  }, [isLearner, pathname]);

  return null;
}
