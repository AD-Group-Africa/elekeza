'use client';

import { HeartHandshake } from 'lucide-react';
import { Button, EmptyState } from '@/components/ui';

/** What a learner sees until a parent or guardian has agreed. Kept short and plain. */
export function ConsentWaiting({ onSignOut }: { onSignOut: () => void }) {
  return (
    <main className="flex min-h-screen items-center justify-center p-4" style={{ background: 'var(--bg-gradient)' }}>
      <div data-testid="consent-waiting">
        <h1 className="sr-only">Waiting for your parent or guardian</h1>
        <EmptyState
          className="max-w-md"
          icon={<HeartHandshake size={48} />}
          title="Your parent or guardian needs to say yes first."
          description="Ask them to sign in to Elekeza, or ask your teacher for help. You have done nothing wrong."
          action={
            <div className="flex flex-wrap justify-center gap-3">
              <Button onClick={() => window.location.reload()}>Check again</Button>
              <Button variant="secondary" onClick={onSignOut}>
                Sign out
              </Button>
            </div>
          }
        />
      </div>
    </main>
  );
}
