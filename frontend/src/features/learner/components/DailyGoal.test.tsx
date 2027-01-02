import { render, screen } from '@testing-library/react';
import { expect, it } from 'vitest';
import type { Gamification } from '../api';
import { DailyGoal } from './DailyGoal';

const game = (completedToday?: number, lessonsToDo?: number): Gamification => ({
  level: 1,
  levelName: 'Seed',
  points: 0,
  nextLevelPoints: 50,
  stars: 0,
  achievements: [],
  completedToday,
  lessonsToDo,
});

it('offers one lesson when there is one to do', () => {
  render(<DailyGoal game={game(0, 3)} />);
  expect(screen.getByRole('link', { name: 'Choose a lesson' })).toHaveAttribute('href', '/student-lessons');
});

it('says well done once a lesson is finished, even if none is left', () => {
  render(<DailyGoal game={game(1, 0)} />);
  expect(screen.getByText(/You finished a lesson today/)).toBeInTheDocument();
  expect(screen.queryByRole('link')).not.toBeInTheDocument();
});

it('sets no goal that cannot be reached', () => {
  const { container } = render(<DailyGoal game={game(0, 0)} />);
  expect(container).toBeEmptyDOMElement();
});
