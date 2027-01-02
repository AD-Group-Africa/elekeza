'use client';

import Link from 'next/link';
import { useMutation } from '@tanstack/react-query';
import { Alert, Button, Card } from '@/components/ui';
import { ROUTES } from '@/config/routes';
import { getErrorMessage } from '@/lib/api';
import { lessonsApi } from '../api';

const MIN_LETTERS = 3;

/**
 * Searches inside lessons, not only their titles. It runs on a button press
 * rather than on every key, because each search can use the paid AI service.
 */
export function LessonTextSearch({ query }: { query: string }) {
  const search = useMutation({ mutationFn: (q: string) => lessonsApi.search(q) });
  const text = query.trim();
  if (text.length < MIN_LETTERS) return null;
  const isCurrent = search.variables === text;

  return (
    <div className="space-y-3">
      <Button variant="secondary" onClick={() => search.mutate(text)} loading={search.isPending}>
        Search inside lessons for “{text}”
      </Button>
      {isCurrent && search.isError && (
        <Alert tone="error">{getErrorMessage(search.error, 'Search did not work. Please try again.')}</Alert>
      )}
      {isCurrent && search.data && (
        <Card title="Found inside lessons">
          <div aria-live="polite">
            {search.data.results.length === 0 ? (
              <p className="text-sm text-fg-muted">Nothing found. Try other words.</p>
            ) : (
              <ul className="space-y-3">
                {search.data.results.map((result) => (
                  <li key={result.lessonId}>
                    <Link href={ROUTES.lesson(result.lessonId)} className="font-semibold text-purple-200 underline">
                      {result.title || 'Untitled'}
                    </Link>
                    {result.snippet && <p className="text-sm text-fg-muted">{result.snippet}…</p>}
                  </li>
                ))}
              </ul>
            )}
          </div>
        </Card>
      )}
    </div>
  );
}
