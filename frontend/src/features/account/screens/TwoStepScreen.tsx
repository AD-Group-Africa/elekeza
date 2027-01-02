'use client';

/** Turn two-step sign-in on or off (platform administrators). */

import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, Button, Card, Field, LoadingState, PageHeader, TextInput } from '@/components/ui';
import { PasswordInput } from '@/features/auth/components/PasswordInput';
import { getErrorMessage } from '@/lib/api';
import { twoStepApi, twoStepKeys } from '../twoStepApi';

const TRY_AGAIN = 'That did not work. Please try again.';

export default function TwoStepScreen() {
  const queryClient = useQueryClient();
  const status = useQuery({ queryKey: twoStepKeys.status, queryFn: twoStepApi.status });
  const [password, setPassword] = useState('');
  const [code, setCode] = useState('');

  const refresh = async () => {
    setPassword('');
    setCode('');
    await queryClient.invalidateQueries({ queryKey: twoStepKeys.status });
  };
  const setup = useMutation({ mutationFn: () => twoStepApi.setup(password) });
  const enable = useMutation({ mutationFn: () => twoStepApi.enable(code), onSuccess: refresh });
  const disable = useMutation({
    mutationFn: () => twoStepApi.disable(password, code),
    onSuccess: async () => {
      setup.reset();
      enable.reset();
      await refresh();
    },
  });

  const passwordField = (
    <Field id="two-step-password" label="Your password">
      <PasswordInput
        id="two-step-password"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        autoComplete="current-password"
        required
      />
    </Field>
  );
  const codeField = (label: string) => (
    <Field id="two-step-code" label={label}>
      <TextInput
        id="two-step-code"
        value={code}
        onChange={(e) => setCode(e.target.value)}
        autoComplete="one-time-code"
        required
      />
    </Field>
  );

  return (
    <div className="mx-auto max-w-xl space-y-6">
      <PageHeader
        title="Two-step sign-in"
        description="Sign in with your password and a code from an authenticator app on your phone."
      />
      {status.isLoading ? (
        <LoadingState />
      ) : !status.data ? (
        <Alert tone="error">{getErrorMessage(status.error, 'Could not load this page. Please try again.')}</Alert>
      ) : !status.data.available ? (
        <Alert tone="info">Two-step sign-in is for platform administrators.</Alert>
      ) : enable.data ? (
        <Card title="Save your recovery codes">
          <p className="mb-3 text-sm text-purple-300">
            Two-step sign-in is on. If you lose your phone, each of these codes signs you in once. Keep them somewhere
            safe. They are not shown again.
          </p>
          <ul className="grid grid-cols-2 gap-2 font-mono text-purple-100" data-testid="recovery-codes">
            {enable.data.recoveryCodes.map((c) => (
              <li key={c}>{c}</li>
            ))}
          </ul>
        </Card>
      ) : status.data.enabled ? (
        <Card title="Two-step sign-in is on">
          <form
            className="space-y-4"
            onSubmit={(e) => {
              e.preventDefault();
              disable.mutate();
            }}
          >
            <p className="text-sm text-purple-300">To turn it off, enter your password and a current code.</p>
            {passwordField}
            {codeField('Code from your app, or a recovery code')}
            {disable.isError && <Alert tone="error">{getErrorMessage(disable.error, TRY_AGAIN)}</Alert>}
            <Button type="submit" variant="danger" loading={disable.isPending}>
              Turn off
            </Button>
          </form>
        </Card>
      ) : setup.data ? (
        <Card title="Add Elekeza to your authenticator app">
          <form
            className="space-y-4"
            onSubmit={(e) => {
              e.preventDefault();
              enable.mutate();
            }}
          >
            <p className="text-sm text-purple-300">
              In the app, choose to enter a setup key, then type this key. On your phone you can{' '}
              <a href={setup.data.otpauthUri} className="underline hover:text-white">
                open it in the app
              </a>{' '}
              instead.
            </p>
            <p className="break-all rounded-lg bg-white/5 p-3 font-mono text-purple-100" data-testid="two-step-secret">
              {setup.data.secret}
            </p>
            {codeField('6-digit code from the app')}
            {enable.isError && <Alert tone="error">{getErrorMessage(enable.error, TRY_AGAIN)}</Alert>}
            <Button type="submit" loading={enable.isPending}>
              Turn on
            </Button>
          </form>
        </Card>
      ) : (
        <Card title="Two-step sign-in is off">
          <form
            className="space-y-4"
            onSubmit={(e) => {
              e.preventDefault();
              setup.mutate();
            }}
          >
            {passwordField}
            {setup.isError && <Alert tone="error">{getErrorMessage(setup.error, TRY_AGAIN)}</Alert>}
            <Button type="submit" loading={setup.isPending}>
              Set it up
            </Button>
          </form>
        </Card>
      )}
    </div>
  );
}
