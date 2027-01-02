'use client';

import { useEffect, useState } from 'react';
import { useMutation, useQuery } from '@tanstack/react-query';
import { Alert, Button, Field, TextInput } from '@/components/ui';
import { getErrorMessage } from '@/lib/api';
import { formatDate, formatKes } from '@/lib/format';
import { toMsisdn } from '@/lib/phone';
import { billingApi, billingKeys, type PlanPayment } from '../api';

const CHECK_EVERY_MS = 3_000;
/** After this the prompt on the phone has certainly gone. */
const PROMPT_LIFE_MS = 120_000;

/**
 * Sends an M-Pesa prompt and follows it until Safaricom confirms or refuses.
 * The amount comes from the server; this form only sends a phone number.
 */
export function MpesaPayment({
  id,
  amount,
  practiceMode,
  start,
  check,
  onPaid,
}: {
  /** Unique prefix for element ids. */
  id: string;
  amount: number;
  practiceMode: boolean;
  start: (phone: string) => Promise<PlanPayment>;
  check: (paymentId: number) => Promise<PlanPayment>;
  onPaid: () => void;
}) {
  const [phone, setPhone] = useState('');
  const [phoneError, setPhoneError] = useState('');
  const [late, setLate] = useState(false);

  const pay = useMutation({ mutationFn: start, onMutate: () => setLate(false) });
  const paymentId = pay.data?.id;

  const { data: payment = pay.data } = useQuery({
    queryKey: billingKeys.payment(paymentId ?? 0),
    queryFn: () => check(paymentId!),
    enabled: paymentId !== undefined,
    refetchInterval: (query) =>
      query.state.data?.progress === 'PAID' || query.state.data?.progress === 'FAILED' ? false : CHECK_EVERY_MS,
  });
  const progress = payment?.progress;

  useEffect(() => {
    if (progress === 'PAID') onPaid();
    // only when the payment changes state, not when the parent passes a new function
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [progress]);

  useEffect(() => {
    if (paymentId === undefined) return;
    const timer = setTimeout(() => setLate(true), PROMPT_LIFE_MS);
    return () => clearTimeout(timer);
  }, [paymentId]);

  const practice = useMutation({ mutationFn: () => billingApi.confirmPractice(paymentId!) });

  const submit = (e: React.FormEvent) => {
    e.preventDefault();
    const msisdn = toMsisdn(phone);
    if (!msisdn) return setPhoneError('Enter a Safaricom number like 0712 345 678.');
    setPhoneError('');
    pay.mutate(msisdn);
  };

  const waiting = progress === 'WAITING' && !late;

  return (
    <div className="space-y-4">
      <form onSubmit={submit} className="space-y-4">
        <Field id={`${id}-phone`} label="M-Pesa phone number">
          <TextInput
            id={`${id}-phone`}
            type="tel"
            value={phone}
            onChange={(e) => setPhone(e.target.value)}
            placeholder="0712 345 678"
            autoComplete="tel"
          />
        </Field>
        {phoneError && <Alert tone="error">{phoneError}</Alert>}
        <Button type="submit" size="lg" className="w-full" loading={pay.isPending} disabled={waiting}>
          {`Pay ${formatKes(amount)} with M-Pesa`}
        </Button>
      </form>

      {pay.isError && (
        <Alert tone="error">{getErrorMessage(pay.error, 'The payment could not start. Please try again.')}</Alert>
      )}
      {waiting && !practiceMode && (
        <Alert tone="info">Check your phone and enter your M-Pesa PIN. This page updates by itself.</Alert>
      )}
      {waiting && practiceMode && (
        <Alert tone="warning">
          <p>Practice mode: no money moves and no message is sent to the phone.</p>
          <Button className="mt-3" variant="secondary" onClick={() => practice.mutate()} loading={practice.isPending}>
            Pretend the payment went through
          </Button>
        </Alert>
      )}
      {practice.isError && <Alert tone="error">Practice payments work only on a developer&apos;s own computer.</Alert>}
      {progress === 'WAITING' && late && (
        <Alert tone="warning">
          We have not heard from M-Pesa yet. If you entered your PIN, wait: this page updates when M-Pesa confirms. If
          you did not, you can try again.
        </Alert>
      )}
      {progress === 'CHECKING' && (
        <Alert tone="info">We are confirming your payment with M-Pesa. Please do not pay again.</Alert>
      )}
      {progress === 'FAILED' && (
        <Alert tone="error">
          The payment was cancelled or did not go through. Nothing was charged. You can try again.
        </Alert>
      )}
      {progress === 'PAID' && (
        <Alert tone="success">
          Payment received. Thank you! Your plan is paid until {formatDate(payment?.paidUntil)}.
        </Alert>
      )}
    </div>
  );
}
