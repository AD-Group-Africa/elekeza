'use client';

import { useId, useState, type ReactNode } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { ShieldCheck, ShieldOff, Trash2 } from 'lucide-react';
import { Alert, Badge, Button, Card, Field, LoadingState, PageHeader, Select, TextInput } from '@/components/ui';
import { useAuth } from '@/features/auth';
import { formatDateTime } from '@/lib/format';
import { cn } from '@/lib/cn';
import { guardianApi, guardianKeys } from '@/features/guardian/api';
import { privacyApi, privacyKeys, type ConsentPolicyItem, type ConsentRecord } from '../api';
import { stashErasureNote } from '../erasureHandoff';

/** The one consent that is recorded against a learner rather than the caller. */
const LEARNER_CONSENT = 'LEARNER_DATA_PROCESSING';

/** GUARDIAN_DATA_PROCESSING → "Guardian data processing". */
function readableType(type: string): string {
  const words = type.toLowerCase().replace(/_/g, ' ');
  return words.charAt(0).toUpperCase() + words.slice(1);
}

function ConsentRow({
  item,
  active,
  busy,
  blocked,
  note,
  onGrant,
  onWithdraw,
}: {
  item: ConsentPolicyItem;
  active?: ConsentRecord;
  busy: boolean;
  /** True when this consent cannot be given here (e.g. no learner to consent for). */
  blocked?: boolean;
  note?: ReactNode;
  onGrant: (type: string) => void;
  onWithdraw: (id: number) => void;
}) {
  return (
    <li className="border-b border-line py-4 last:border-b-0">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div className="min-w-0 flex-1">
          <div className="mb-1 flex flex-wrap items-center gap-2">
            <span className="font-semibold text-fg">{readableType(item.type)}</span>
            {active ? <Badge tone="success">Given</Badge> : <Badge tone="neutral">Not given</Badge>}
          </div>
          <p className="text-sm text-fg-muted">{item.text}</p>
          {active && (
            <p className="mt-1 text-xs text-fg-subtle">
              Agreed {formatDateTime(active.grantedAt)} · policy v{active.policyVersion} · recorded as{' '}
              {active.source.toLowerCase()}
            </p>
          )}
          {note && <p className="mt-1 text-xs text-fg-subtle">{note}</p>}
        </div>
        <div className="shrink-0">
          {active ? (
            <Button variant="secondary" size="sm" loading={busy} onClick={() => onWithdraw(active.id)}>
              Withdraw
            </Button>
          ) : blocked ? null : (
            <Button
              size="sm"
              icon={<ShieldCheck size={16} aria-hidden="true" />}
              loading={busy}
              onClick={() => onGrant(item.type)}
            >
              Give consent
            </Button>
          )}
        </div>
      </div>
    </li>
  );
}

export default function PrivacyScreen() {
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const confirmId = useId();
  const reasonId = useId();
  const wardFieldId = useId();

  const [erasureConfirm, setErasureConfirm] = useState('');
  const [erasureReason, setErasureReason] = useState('');
  const [chosenWardId, setChosenWardId] = useState<number | null>(null);

  // Only guardians may read /guardian/wards; every other role consents for itself.
  const isGuardian = user?.role === 'GUARDIAN';
  const wards = useQuery({ queryKey: guardianKeys.wards, queryFn: guardianApi.wards, enabled: isGuardian });
  const wardList = wards.data ?? [];
  const wardId = chosenWardId ?? wardList[0]?.id ?? null;
  const wardLabel = wardList.find((ward) => ward.id === wardId)?.name || (wardId ? `Learner ${wardId}` : '');
  const noWards = isGuardian && !wards.isLoading && wardList.length === 0;

  const policy = useQuery({ queryKey: privacyKeys.policy, queryFn: privacyApi.policy });
  const active = useQuery({ queryKey: privacyKeys.active, queryFn: privacyApi.active });
  const history = useQuery({ queryKey: privacyKeys.history, queryFn: privacyApi.mine });
  const erasureHistory = useQuery({ queryKey: privacyKeys.erasureHistory, queryFn: privacyApi.history });

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: privacyKeys.active });
    void queryClient.invalidateQueries({ queryKey: privacyKeys.history });
  };

  /** The learner a consent is recorded against, or null for "about me". */
  const subjectFor = (type: string) => (isGuardian && type === LEARNER_CONSENT ? wardId : null);

  /** The current record for a consent type, scoped to the selected learner. */
  const activeFor = (type: string) => {
    const subject = subjectFor(type);
    return (active.data ?? []).find(
      (record) => record.type === type && !record.withdrawnAt && (record.subjectUserId ?? null) === subject,
    );
  };

  const grant = useMutation({
    mutationFn: ({ type, subjectUserId }: { type: string; subjectUserId?: number }) =>
      privacyApi.grant(type, subjectUserId),
    onSuccess: refresh,
  });

  const withdraw = useMutation({
    mutationFn: (id: number) => privacyApi.withdraw(id),
    onSuccess: refresh,
  });

  const erase = useMutation({
    mutationFn: () => privacyApi.eraseSelf(erasureReason.trim() || undefined),
    onSuccess: (result) => {
      // Erasure deletes the account's refresh tokens and deactivates it, so every
      // request still in flight from this page answers 401. The API client would
      // then reload /login mid-render and drop the explanation, so hold the
      // server's own note for that one page load and navigate deliberately.
      stashErasureNote(result?.note);
      window.location.replace('/login?erased=1');
    },
  });

  const allRecords = history.data ?? [];
  const withdrawn = allRecords.filter((record) => record.withdrawnAt);

  const loading = policy.isLoading || active.isLoading;
  const loadError = policy.error ?? active.error;
  const mutationError = grant.error ?? withdraw.error ?? erase.error;
  const mutationMessage = mutationError instanceof Error ? mutationError.message : null;

  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader
        title="Privacy & data"
        description="What you have agreed to, what this account holds, and how to remove it."
        actions={policy.data ? <Badge tone="info">Policy v{policy.data.version}</Badge> : undefined}
      />

      {loading ? (
        <LoadingState label="Loading your privacy settings…" />
      ) : loadError ? (
        <Alert tone="error">
          {loadError instanceof Error ? loadError.message : 'Could not load your privacy settings.'}
        </Alert>
      ) : (
        <div className="space-y-4">
          {mutationMessage && <Alert tone="error">{mutationMessage}</Alert>}

          <Card title="Your consents" padding="lg">
            <p className="mb-3 text-sm text-fg-muted">
              These are recorded against your account with the wording below. Withdrawing consent stops future
              processing; it does not delete records your school is required to keep.
            </p>

            {isGuardian && (
              <div className="mb-3">
                {wardList.length > 1 ? (
                  <Field
                    id={wardFieldId}
                    label="Learner consents apply to"
                    hint="Each child is consented for separately, and only a child currently linked to you can be consented for."
                  >
                    <Select
                      id={wardFieldId}
                      value={wardId ?? ''}
                      onChange={(event) => setChosenWardId(Number(event.target.value))}
                    >
                      {wardList.map((ward) => (
                        <option key={ward.id} value={ward.id}>
                          {ward.name || `Learner ${ward.id}`}
                        </option>
                      ))}
                    </Select>
                  </Field>
                ) : wardList.length === 1 ? (
                  <p className="text-sm text-fg-muted">
                    Learner consents apply to <span className="font-semibold text-fg">{wardLabel}</span>.
                  </p>
                ) : null}
                {noWards && (
                  <Alert tone="info">
                    No child is linked to this account, so there is no learner to consent for. A school administrator
                    links guardians to learners.
                  </Alert>
                )}
              </div>
            )}

            {policy.data && policy.data.consents.length > 0 ? (
              <ul>
                {policy.data.consents.map((item) => {
                  const current = activeFor(item.type);
                  const blocked = item.type === LEARNER_CONSENT && isGuardian && (noWards || wards.isLoading);
                  return (
                    <ConsentRow
                      key={item.type}
                      item={item}
                      active={current}
                      busy={
                        (grant.isPending && grant.variables?.type === item.type) ||
                        (withdraw.isPending && withdraw.variables === current?.id)
                      }
                      blocked={blocked}
                      note={
                        item.type === LEARNER_CONSENT && isGuardian && wardLabel
                          ? `Recorded against ${wardLabel}.`
                          : undefined
                      }
                      onGrant={(type) => grant.mutate({ type, subjectUserId: subjectFor(type) ?? undefined })}
                      onWithdraw={(id) => withdraw.mutate(id)}
                    />
                  );
                })}
              </ul>
            ) : (
              <p className="text-sm text-fg-muted">No consent wording is published for this environment.</p>
            )}
          </Card>

          <Card title="Consent history" padding="lg">
            {allRecords.length === 0 ? (
              <p className="text-sm text-fg-muted">No consent has been recorded for this account yet.</p>
            ) : (
              <ul className="space-y-2 text-sm">
                {allRecords.map((record) => (
                  <li
                    key={record.id}
                    className="flex flex-wrap items-center justify-between gap-2 border-b border-line py-2 last:border-b-0"
                  >
                    <span className="text-fg">{readableType(record.type)}</span>
                    <span className={cn('text-xs', record.withdrawnAt ? 'text-fg-subtle' : 'text-ok')}>
                      {record.withdrawnAt
                        ? `Withdrawn ${formatDateTime(record.withdrawnAt)}`
                        : `Active since ${formatDateTime(record.grantedAt)}`}
                    </span>
                  </li>
                ))}
              </ul>
            )}
            {withdrawn.length > 0 && (
              <p className="mt-3 text-xs text-fg-subtle">
                Withdrawn records are kept as evidence that consent existed and was removed. They are retained for the
                period in the retention policy, then deleted.
              </p>
            )}
          </Card>

          {/* Erasure cannot be undone, so the server refuses it from a learner's own account. */}
          {user?.role === 'STUDENT' ? (
            <Card title="Erase this account" padding="lg">
              <p className="text-sm text-fg-muted">
                Ask your parent, guardian or school if you want your account erased. They can do it for you.
              </p>
            </Card>
          ) : (
            <Card title="Erase this account" padding="lg" className="border-danger/40">
              <Alert tone="warning" className="mb-4">
                <p className="font-semibold">This cannot be undone.</p>
                <p className="mt-1">
                  Erasure removes your name, email, phone, password, support needs, preferences, notes and messages. It
                  also blanks written answers, revokes guardian links, withdraws consents and deactivates the account.
                  Its stored refresh tokens are deleted, so no sign-in survives, and an access cookie still in a browser
                  stops working because the account is no longer active. Attendance, marks and payment records stay with
                  your school. This is a technical description, not a legal ruling.
                </p>
              </Alert>

              <div className="space-y-3">
                <Field
                  id={reasonId}
                  label="Reason (optional)"
                  hint="Shared with your school administrator only if they are assisting you."
                >
                  <TextInput
                    id={reasonId}
                    value={erasureReason}
                    onChange={(event) => setErasureReason(event.target.value)}
                    maxLength={255}
                    placeholder="Moving schools, request from guardian…"
                  />
                </Field>

                <Field
                  id={confirmId}
                  label="Type ERASE to confirm"
                  hint="This guards against an accidental tap; it is not a password."
                >
                  <TextInput
                    id={confirmId}
                    value={erasureConfirm}
                    onChange={(event) => setErasureConfirm(event.target.value)}
                    autoComplete="off"
                    spellCheck={false}
                    placeholder="ERASE"
                  />
                </Field>

                <Button
                  variant="danger"
                  icon={<Trash2 size={16} aria-hidden="true" />}
                  disabled={erasureConfirm.trim().toUpperCase() !== 'ERASE'}
                  loading={erase.isPending}
                  onClick={() => erase.mutate()}
                >
                  Erase my account
                </Button>
              </div>
            </Card>
          )}

          {erasureHistory.data && erasureHistory.data.length > 0 && (
            <Card title="Past erasure requests" padding="lg">
              <ul className="space-y-2 text-sm">
                {erasureHistory.data.map((entry) => (
                  <li
                    key={entry.id}
                    className="flex flex-wrap items-center justify-between gap-2 border-b border-line py-2 last:border-b-0"
                  >
                    <span className="text-fg">{entry.reason}</span>
                    <span className="text-xs text-fg-subtle">
                      {formatDateTime(entry.completedAt ?? entry.requestedAt)}
                      {entry.alreadyErased ? ' · already erased' : ''}
                    </span>
                  </li>
                ))}
              </ul>
            </Card>
          )}

          <p className="text-xs text-fg-subtle">
            <ShieldOff size={12} className="mr-1 inline" aria-hidden="true" />
            Data retention runs on a schedule; asking for erasure here does not shorten the retention period for records
            your school must keep.
          </p>
        </div>
      )}
    </div>
  );
}
