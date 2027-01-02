import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { lessonsApi, type EditableLesson } from '../api';
import { LessonReview } from './LessonReview';

const show = (props: { reviewed?: boolean; unsaved?: boolean; onReviewed?: () => void }) =>
  render(
    <QueryClientProvider client={new QueryClient()}>
      <LessonReview lessonId={7} reviewed={false} onReviewed={() => {}} {...props} />
    </QueryClientProvider>,
  );
const button = () => screen.getByRole('button', { name: 'I have checked this lesson' });

afterEach(() => vi.restoreAllMocks());

it('marks the lesson as checked', async () => {
  const review = vi.spyOn(lessonsApi, 'review').mockResolvedValue({} as EditableLesson);
  const onReviewed = vi.fn();
  show({ onReviewed });
  fireEvent.click(button());
  await waitFor(() => expect(onReviewed).toHaveBeenCalled());
  expect(review).toHaveBeenCalledWith(7);
});

it('waits until changes are saved', () => {
  show({ unsaved: true });
  expect(button()).toBeDisabled();
  expect(screen.getByText('Save your changes first.')).toBeInTheDocument();
});

it('shows when a lesson is already checked', () => {
  show({ reviewed: true });
  expect(screen.queryByRole('button')).not.toBeInTheDocument();
  expect(screen.getByText(/ready to assign/)).toBeInTheDocument();
});
