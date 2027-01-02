'use client';

/**
 * Change your own password. People signing in with a temporary password are
 * sent here first; the server refuses everything else until they finish.
 * The page has no app menu because, in that state, no other page would work.
 */

import { useEffect, useState } from 'react';
import { useRouter } from 'next/navigation';
import { Alert, Button, Field, LoadingState } from '@/components/ui';
import { getErrorMessage } from '@/lib/api';
import { roleHome } from '@/lib/roles';
import { useAuth } from '../AuthProvider';
import { AuthCard } from '../components/AuthCard';
import { PasswordInput } from '../components/PasswordInput';
import { PASSWORD_HINT, newPasswordProblem } from '../passwordRules';

export default function ChangePasswordScreen() {
  const { user, loading, changePassword, logout } = useAuth();
  const router = useRouter();
  const [current, setCurrent] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!loading && !user) router.replace('/login');
  }, [loading, user, router]);

  if (!user) {
    return (
      <main className="flex min-h-screen items-center justify-center">
        <LoadingState label={loading ? 'Loading…' : 'Taking you to sign in…'} />
      </main>
    );
  }

  const required = user.mustChangePassword === true;

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    const problem = newPasswordProblem(password, confirm);
    setError(problem ?? '');
    if (problem) return;
    setBusy(true);
    try {
      const updated = await changePassword(current, password);
      router.replace(roleHome(updated.role));
    } catch (err) {
      setError(getErrorMessage(err, 'Your password could not be changed. Please try again.'));
      setBusy(false);
    }
  };

  return (
    <AuthCard
      title={required ? 'Choose Your Own Password' : 'Change Password'}
      subtitle={
        required
          ? 'You signed in with a temporary password. Choose a new one that only you know.'
          : 'This signs you out on your other devices.'
      }
    >
      <form onSubmit={submit} className="space-y-4" data-testid="change-password-form">
        <Field id="current-password" label={required ? 'Temporary password' : 'Current password'}>
          <PasswordInput
            id="current-password"
            value={current}
            onChange={(e) => setCurrent(e.target.value)}
            required
            autoComplete="current-password"
          />
        </Field>
        <Field id="new-password" label="New password" hint={PASSWORD_HINT}>
          <PasswordInput
            id="new-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
            minLength={8}
            autoComplete="new-password"
            aria-describedby="new-password-hint"
          />
        </Field>
        <Field id="confirm-password" label="Type the new password again">
          <PasswordInput
            id="confirm-password"
            value={confirm}
            onChange={(e) => setConfirm(e.target.value)}
            required
            minLength={8}
            autoComplete="new-password"
          />
        </Field>
        {error && <Alert tone="error">{error}</Alert>}
        <Button type="submit" size="lg" className="w-full" loading={busy} data-testid="change-password-submit">
          {busy ? 'Saving…' : 'Save new password'}
        </Button>
      </form>
      <p className="mt-6 text-center text-sm">
        <button
          type="button"
          onClick={required ? logout : () => router.back()}
          className="text-purple-300 underline hover:text-white"
        >
          {required ? 'Sign out' : 'Cancel'}
        </button>
      </p>
    </AuthCard>
  );
}
