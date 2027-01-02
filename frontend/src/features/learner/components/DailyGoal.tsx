import Link from 'next/link';
import { ROUTES } from '@/config/routes';
import type { Gamification } from '../api';

/**
 * One small goal a day. Missing it costs nothing and is never mentioned.
 * Hidden when there is no lesson left to finish, so it is always possible.
 */
export function DailyGoal({ game }: { game: Gamification }) {
  const done = (game.completedToday ?? 0) > 0;
  if (!done && !game.lessonsToDo) return null;

  return (
    <div className="flex flex-wrap items-center gap-3 rounded-2xl bg-white/10 p-4" data-testid="daily-goal">
      <span className="text-2xl" aria-hidden="true">
        {done ? '✅' : '🌤️'}
      </span>
      <p className="flex-1 text-purple-100">
        {done ? 'You finished a lesson today. Well done!' : "Today's goal: finish one lesson."}
      </p>
      {!done && (
        <Link href={ROUTES.studentLessons} className="font-semibold text-purple-100 underline underline-offset-2">
          Choose a lesson
        </Link>
      )}
    </div>
  );
}
