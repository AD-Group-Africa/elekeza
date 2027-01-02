'use client';

import { Suspense, useEffect, useRef, useState } from 'react';
import Link from 'next/link';
import { useSearchParams } from 'next/navigation';
import { Alert, Button, Field, TextInput } from '@/components/ui';
import {
  CONNECTION_ERROR_MESSAGE,
  getErrorCode,
  getErrorMessage,
  getErrorStatus,
  isConnectionFailure,
} from '@/lib/api';
import { ERASURE_FALLBACK_NOTE, clearErasureNote, peekErasureNote } from '@/features/privacy/erasureHandoff';
import { useAuth } from '../AuthProvider';
import { AuthCard } from '../components/AuthCard';
import { PasswordInput } from '../components/PasswordInput';

function loginErrorMessage(err: unknown): string {
  if (isConnectionFailure(err)) return CONNECTION_ERROR_MESSAGE;
  const status = getErrorStatus(err);
  if (status === 401 || status === 400) return 'Invalid email or password.';
  return getErrorMessage(err, 'Sign-in failed. Please try again.');
}

function LoginForm() {
  const params = useSearchParams();
  const welcome = params.get('welcome') === '1';
  const erased = params.get('erased') === '1';
  const [email, setEmail] = useState(params.get('email') ?? '');
  const [password, setPassword] = useState('');
  const [code, setCode] = useState('');
  const [codeNeeded, setCodeNeeded] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const { login } = useAuth();

  // Erasure holds the server's note for exactly this one page load; read it in
  // an effect (not during render) so server rendering and hydration agree, then
  // consume it so a reload or back navigation falls back instead of replaying.
  const [erasedNote, setErasedNote] = useState<string | null>(null);
  const [noteReady, setNoteReady] = useState(false);
  const readNote = useRef<string | null | undefined>(undefined);
  useEffect(() => {
    if (!erased) return;
    if (readNote.current === undefined) {
      readNote.current = peekErasureNote();
      clearErasureNote();
    }
    setErasedNote(readNote.current);
    setNoteReady(true);
  }, [erased]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setBusy(true);
    try {
      await login(email, password, codeNeeded ? { code } : undefined); // navigates to the role's home
    } catch (err) {
      if (getErrorCode(err) === 'MFA_REQUIRED') setCodeNeeded(true);
      else setError(loginErrorMessage(err));
      setBusy(false);
    }
  };

  return (
    <AuthCard title="Welcome Back" withLogo>
      {erased && noteReady && (
        <Alert tone="success" className="mb-4">
          {erasedNote ?? ERASURE_FALLBACK_NOTE}
        </Alert>
      )}
      {welcome && (
        <Alert tone="success" className="mb-4">
          Your school is registered. Sign in with the admin account you just created.
        </Alert>
      )}
      <form onSubmit={handleSubmit} className="space-y-4">
        <Field id="login-email" label="Email">
          <TextInput
            id="login-email"
            type="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            placeholder="Enter your email"
            autoComplete="email"
            required
          />
        </Field>
        <Field id="login-password" label="Password">
          <PasswordInput
            id="login-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            placeholder="Enter your password"
            autoComplete="current-password"
            required
          />
        </Field>
        {codeNeeded && (
          <Field id="login-code" label="Two-step code" hint="From your authenticator app, or a recovery code.">
            <TextInput
              id="login-code"
              value={code}
              onChange={(e) => setCode(e.target.value)}
              autoComplete="one-time-code"
              autoFocus
              required
            />
          </Field>
        )}
        <div className="text-right">
          <Link href="/forgot-password" className="text-sm text-purple-300 hover:text-purple-200">
            Forgot password?
          </Link>
        </div>
        {error && <Alert tone="error">{error}</Alert>}
        <Button type="submit" size="lg" className="w-full" disabled={busy}>
          Login
        </Button>
      </form>
      <p className="mt-6 text-center text-sm text-fg-muted">
        Don&apos;t have an account?{' '}
        <Link href="/register" className="font-semibold text-purple-200 underline underline-offset-2 hover:text-white">
          Register
        </Link>
      </p>
    </AuthCard>
  );
}

export default function LoginScreen() {
  return (
    <Suspense fallback={<main className="min-h-screen" />}>
      <LoginForm />
    </Suspense>
  );
}
