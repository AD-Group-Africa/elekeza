import type { ReactElement } from 'react';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { lessonsApi, type AdaptedLesson } from '../api';
import { AdaptedLessonView } from './AdaptedLessonView';

const show = (ui: ReactElement) => render(<QueryClientProvider client={new QueryClient()}>{ui}</QueryClientProvider>);
const version = (aiWritten: boolean) =>
  ({ code: 'clearer', label: 'Clearer', text: 'Rewritten text', aiWritten }) as AdaptedLesson;
const checked = <p>Checked lesson</p>;

afterEach(() => vi.restoreAllMocks());

it('says when AI wrote the version', async () => {
  vi.spyOn(lessonsApi, 'adapted').mockResolvedValue(version(true));
  show(<AdaptedLessonView lessonId="1" code="clearer" asWritten={checked} tailored />);
  expect(screen.getByText('Checked lesson')).toBeInTheDocument(); // readable while it waits
  expect(await screen.findByText('Rewritten text')).toBeInTheDocument();
  expect(screen.getByText(/AI wrote this version/)).toBeInTheDocument();
  expect(screen.queryByText('Checked lesson')).not.toBeInTheDocument();
});

it('keeps the checked lesson when the AI could not write one, or the request fails', async () => {
  vi.spyOn(lessonsApi, 'adapted').mockResolvedValueOnce(version(false)).mockRejectedValueOnce(new Error('down'));
  for (const id of ['1', '2']) {
    const { unmount } = show(<AdaptedLessonView lessonId={id} code="clearer" asWritten={checked} tailored />);
    expect(await screen.findByText(/Your own version is not ready yet/)).toBeInTheDocument();
    expect(screen.getByText('Checked lesson')).toBeInTheDocument();
    expect(screen.queryByText('Rewritten text')).not.toBeInTheDocument();
    unmount();
  }
});

it('still shows a plain layout the learner asked for', async () => {
  vi.spyOn(lessonsApi, 'adapted').mockResolvedValue(version(false));
  show(<AdaptedLessonView lessonId="1" code="step_by_step" asWritten={checked} />);
  expect(await screen.findByText('Rewritten text')).toBeInTheDocument();
  expect(screen.queryByText(/AI wrote/)).not.toBeInTheDocument();
});
