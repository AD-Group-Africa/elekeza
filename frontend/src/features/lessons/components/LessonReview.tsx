'use client';

import { useMutation, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2 } from 'lucide-react';
import { Alert, Button } from '@/components/ui';
import { getErrorMessage } from '@/lib/api';
import { lessonKeys, lessonsApi } from '../api';

interface Props {
  lessonId: number;
  reviewed: boolean;
  /** Changes on screen must be saved first, or the teacher would confirm an older text. */
  unsaved?: boolean;
  onReviewed: () => void;
}

/** The teacher confirms the lesson and its quiz answers are right. Only then can it be assigned. */
export function LessonReview({ lessonId, reviewed, unsaved = false, onReviewed }: Props) {
  const queryClient = useQueryClient();
  const review = useMutation({
    mutationFn: () => lessonsApi.review(lessonId),
    onSuccess: async () => {
      onReviewed();
      await queryClient.invalidateQueries({ queryKey: lessonKeys.list });
    },
  });

  if (reviewed) return <Alert tone="success">You have checked this lesson. It is ready to assign.</Alert>;

  return (
    <div className="space-y-3">
      <p className="text-sm text-purple-300">
        AI can make mistakes. Read the lesson and check every quiz answer. You can assign it once you have marked it as
        checked.
      </p>
      <Button
        icon={<CheckCircle2 size={18} aria-hidden="true" />}
        onClick={() => review.mutate()}
        disabled={unsaved}
        loading={review.isPending}
        data-testid="lesson-review"
      >
        I have checked this lesson
      </Button>
      {unsaved && <p className="text-sm text-purple-300">Save your changes first.</p>}
      {review.isError && (
        <Alert tone="error">
          {getErrorMessage(review.error, 'Could not mark this lesson as checked. Please try again.')}
        </Alert>
      )}
    </div>
  );
}
