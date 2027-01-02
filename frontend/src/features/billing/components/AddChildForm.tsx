'use client';

import { useState } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import { Alert, Button, Field, Select, TextInput } from '@/components/ui';
import { PasswordInput } from '@/features/auth/components/PasswordInput';
import { privacyApi } from '@/features/privacy/api';
import { getErrorMessage } from '@/lib/api';
import { SUPPORT_NEEDS } from '@/lib/supportNeeds';
import { billingApi, type FamilyChild } from '../api';

/** A parent adds a child who has no school on Elekeza, and agrees to how the child's data is used. */
export function AddChildForm({ onAdded }: { onAdded: (child: FamilyChild) => void }) {
  const [name, setName] = useState('');
  const [password, setPassword] = useState('');
  const [supportNeed, setSupportNeed] = useState('NONE');
  const [consent, setConsent] = useState(false);

  const { data: policy } = useQuery({ queryKey: ['privacy', 'policy'], queryFn: privacyApi.policy });
  const wording = policy?.consents.find((c) => c.type === 'LEARNER_DATA_PROCESSING')?.text;

  const add = useMutation({
    mutationFn: () => billingApi.addChild({ name, password, supportNeed, consent }),
    onSuccess: (child) => {
      setName('');
      setPassword('');
      setSupportNeed('NONE');
      setConsent(false);
      onAdded(child);
    },
  });

  return (
    <form
      onSubmit={(e) => {
        e.preventDefault();
        add.mutate();
      }}
      className="space-y-4"
    >
      <Field id="child-name" label="Child's name">
        <TextInput id="child-name" value={name} onChange={(e) => setName(e.target.value)} autoComplete="off" required />
      </Field>
      <Field id="child-need" label="Learning support">
        <Select id="child-need" value={supportNeed} onChange={(e) => setSupportNeed(e.target.value)}>
          {SUPPORT_NEEDS.map((need) => (
            <option key={need.value} value={need.value}>
              {need.label}
            </option>
          ))}
        </Select>
      </Field>
      <Field id="child-password" label="A password for your child (8 or more, with a letter and a number)">
        <PasswordInput
          id="child-password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          autoComplete="new-password"
          minLength={8}
          required
        />
      </Field>
      <div className="flex items-start gap-3">
        <input
          id="child-consent"
          type="checkbox"
          checked={consent}
          onChange={(e) => setConsent(e.target.checked)}
          disabled={!wording}
          className="mt-1 h-5 w-5 shrink-0 rounded"
        />
        <label htmlFor="child-consent" className="text-sm">
          {wording
            ? `I agree: ${wording} I can change this any time under Privacy & data.`
            : 'Loading the consent wording…'}
        </label>
      </div>
      {add.isError && (
        <Alert tone="error">{getErrorMessage(add.error, 'Could not add your child. Please try again.')}</Alert>
      )}
      <Button type="submit" loading={add.isPending} disabled={!consent}>
        Add my child
      </Button>
    </form>
  );
}
