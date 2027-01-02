import { Badge, type BadgeTone } from '@/components/ui';
import { formatDate } from '@/lib/format';
import type { PlanState, Standing } from '../api';

const LABELS: Record<PlanState, { text: string; tone: BadgeTone }> = {
  NONE: { text: 'No plan yet', tone: 'neutral' },
  ACTIVE: { text: 'Paid', tone: 'success' },
  GRACE: { text: 'Payment due', tone: 'warning' },
  ENDED: { text: 'Ended', tone: 'danger' },
};

export function PlanBadge({ state }: { state: PlanState }) {
  return <Badge tone={LABELS[state].tone}>{LABELS[state].text}</Badge>;
}

/** One sentence that says where the plan stands and what happens next. */
export function planSentence({ state, endsAt, blockedFrom }: Standing): string {
  switch (state) {
    case 'ACTIVE':
      return `Paid until ${formatDate(endsAt)}.`;
    case 'GRACE':
      return `Your plan ended on ${formatDate(endsAt)}. Everything still works until ${formatDate(blockedFrom)}.`;
    case 'ENDED':
      return `Your plan ended on ${formatDate(endsAt)}. New lessons are paused. Existing lessons and records still work.`;
    case 'NONE':
      return 'You have not paid for a plan yet.';
  }
}
