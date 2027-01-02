'use client';

import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRouter } from 'next/navigation';
import { Alert, Button, Card } from '@/components/ui';
import { ROUTES } from '@/config/routes';
import { useAuth } from '@/features/auth';
import { getErrorMessage } from '@/lib/api';
import { billingApi, billingKeys } from '../api';

/** Lessons a child without a school can pick. Shows nothing to a school's learners. */
export function HomeLibrary() {
  const { user } = useAuth();
  const router = useRouter();
  const queryClient = useQueryClient();
  const { data } = useQuery({
    queryKey: billingKeys.library,
    queryFn: billingApi.library,
    enabled: Boolean(user && !user.institutionId),
  });
  const start = useMutation({
    mutationFn: billingApi.startLesson,
    onSuccess: async (_, lessonId) => {
      await queryClient.invalidateQueries();
      router.push(ROUTES.lesson(lessonId));
    },
  });

  const fresh = data?.lessons.filter((l) => !l.opened) ?? [];
  if (!data || fresh.length === 0) return null;

  return (
    <Card role="region" aria-labelledby="home-library">
      <h2 id="home-library" className="mb-3 text-lg font-semibold">
        Choose a new lesson
      </h2>
      {!data.canStart && (
        <Alert tone="info" className="mb-3">
          Ask your parent to pay for the Family plan to start new lessons.
        </Alert>
      )}
      {start.isError && (
        <Alert tone="error" className="mb-3">
          {getErrorMessage(start.error, 'Could not open the lesson. Please try again.')}
        </Alert>
      )}
      <ul className="divide-y divide-line">
        {fresh.map((lesson) => (
          <li key={lesson.id} className="flex items-center justify-between gap-3 py-3">
            <span>{lesson.title}</span>
            <Button
              size="sm"
              onClick={() => start.mutate(lesson.id)}
              disabled={!data.canStart || start.isPending}
              aria-label={`Start ${lesson.title}`}
            >
              Start
            </Button>
          </li>
        ))}
      </ul>
    </Card>
  );
}
