import { Alert } from '@/components/ui';
import { formatDate } from '@/lib/format';
import type { TemporaryPassword } from '../api';

/** Shows a newly issued temporary password. The server never returns it again. */
export function TemporaryPasswordNotice({ issued }: { issued: TemporaryPassword }) {
  return (
    <Alert tone="success">
      <p>New temporary password for {issued.name}. Write it down now, because it is shown only once.</p>
      <dl className="mt-2 space-y-1">
        <div>
          <dt className="inline">Sign-in email: </dt>
          <dd className="inline break-all font-mono">{issued.email}</dd>
        </div>
        <div>
          <dt className="inline">Temporary password: </dt>
          <dd className="inline font-mono" data-testid="temporary-password">
            {issued.tempPassword}
          </dd>
        </div>
      </dl>
      <p className="mt-2">
        They choose their own password when they sign in. This one stops working on {formatDate(issued.expiresAt)}.
      </p>
    </Alert>
  );
}

/** One wording for the confirmation, since the reset signs the person out. */
export function confirmTemporaryPassword(name: string): boolean {
  return window.confirm(
    `Give ${name} a new temporary password? Their old password stops working and they are signed out.`,
  );
}
