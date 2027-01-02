import type { ReactNode } from 'react';
import { Inbox, Loader2 } from 'lucide-react';
import { cn } from '@/lib/cn';
import { Button } from './Button';

/** Consistent loading indicator; announced to screen readers. */
export function LoadingState({ label = 'Loading…', className }: { label?: string; className?: string }) {
  return (
    <div role="status" aria-live="polite" className={cn('flex items-center gap-2 py-6 text-purple-300', className)}>
      <Loader2 size={18} className="animate-spin" aria-hidden="true" />
      <span>{label}</span>
    </div>
  );
}

/** Shown instead of an empty list when the data could not be loaded, so nobody reads a failure as "none". */
export function LoadError({ what, onRetry, className }: { what: string; onRetry: () => void; className?: string }) {
  return (
    <div role="alert" className={cn('glass-card p-6 text-center', className)}>
      <p className="text-purple-200">We could not load {what}. Check your internet connection and try again.</p>
      <div className="mt-4 flex justify-center">
        <Button variant="secondary" onClick={() => onRetry()}>
          Try again
        </Button>
      </div>
    </div>
  );
}

/** Friendly "nothing here yet" panel with an optional next step. */
export function EmptyState({
  icon,
  title,
  description,
  action,
  className,
}: {
  icon?: ReactNode;
  title: ReactNode;
  description?: ReactNode;
  action?: ReactNode;
  className?: string;
}) {
  return (
    <div className={cn('glass-card p-6 text-center', className)}>
      <div className="mx-auto mb-3 flex justify-center text-purple-400" aria-hidden="true">
        {icon ?? <Inbox size={40} />}
      </div>
      <p className="text-purple-200">{title}</p>
      {description && <p className="mt-1 text-sm text-purple-300">{description}</p>}
      {action && <div className="mt-4 flex justify-center">{action}</div>}
    </div>
  );
}
