'use client';

/** Platform console for ADMIN users: overview, schools, users, AI usage, payments, deliveries, operations, audit, flags, health, waitlist. */

import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Bell, Building2, GraduationCap, Users } from 'lucide-react';
import {
  Alert,
  Badge,
  Button,
  Card,
  EmptyState,
  LoadingState,
  PageHeader,
  Select,
  Switch,
  Tabs,
} from '@/components/ui';
import { useAuth } from '@/features/auth';
import { notificationKeys, notificationsApi } from '@/features/notifications/api';
import { formatDateTime } from '@/lib/format';
import { adminApi, adminKeys } from '../api';

type Tab =
  | 'overview'
  | 'schools'
  | 'users'
  | 'ai'
  | 'payments'
  | 'deliveries'
  | 'ops'
  | 'audit'
  | 'flags'
  | 'health'
  | 'waitlist';
const TABS: Array<{ key: Tab; label: string }> = [
  { key: 'overview', label: 'Overview' },
  { key: 'schools', label: 'Schools' },
  { key: 'users', label: 'Users' },
  { key: 'ai', label: 'AI usage' },
  { key: 'payments', label: 'Payments' },
  { key: 'deliveries', label: 'Deliveries' },
  { key: 'ops', label: 'Operations' },
  { key: 'audit', label: 'Audit log' },
  { key: 'flags', label: 'Feature flags' },
  { key: 'health', label: 'System health' },
  { key: 'waitlist', label: 'Waitlist' },
];
const AUDIT_CATEGORIES = ['', 'AUTH', 'ADMIN', 'CONTENT', 'PAYMENT', 'QUIZ', 'LEARNER', 'DEVICE'];

const inputClass = 'rounded border border-white/20 bg-transparent px-2 py-1.5 text-sm text-purple-100';

function Kpi({ icon, label, value }: { icon: React.ReactNode; label: string; value: React.ReactNode }) {
  return (
    <Card className="flex flex-col items-center">
      <span aria-hidden="true" className="mb-2">
        {icon}
      </span>
      <p className="text-sm text-purple-300">{label}</p>
      <p className="text-2xl font-bold text-purple-100">{value}</p>
    </Card>
  );
}

function Overview() {
  const overview = useQuery({ queryKey: adminKeys.platformOverview, queryFn: adminApi.platformOverview });
  const schools = useQuery({ queryKey: adminKeys.institutions, queryFn: adminApi.institutions });
  const notifications = useQuery({ queryKey: notificationKeys.list, queryFn: notificationsApi.list });
  return (
    <div className="space-y-6">
      <div className="grid grid-cols-2 gap-4 md:grid-cols-3">
        <Kpi
          icon={<Building2 size={24} className="text-blue-400" />}
          label="Total Schools"
          value={overview.data?.institutions ?? '—'}
        />
        <Kpi
          icon={<Users size={24} className="text-green-400" />}
          label="Total Users"
          value={overview.data?.totalUsers ?? 0}
        />
        <Kpi
          icon={<GraduationCap size={24} className="text-purple-400" />}
          label="Enrolled Learners"
          value={overview.data?.students ?? 0}
        />
      </div>
      <Card title="Schools">
        {(schools.data ?? []).length === 0 ? (
          <p className="text-purple-300">No schools registered yet.</p>
        ) : (
          <ul className="space-y-1 text-purple-200">
            {schools.data!.map((s) => (
              <li key={s.id}>{s.name}</li>
            ))}
          </ul>
        )}
      </Card>
      <Card
        title={
          <span className="flex items-center gap-2">
            <Bell size={18} aria-hidden="true" /> Notifications
          </span>
        }
      >
        {(notifications.data ?? []).length === 0 ? (
          <p className="text-purple-300">No notifications yet.</p>
        ) : (
          <ul className="space-y-2 text-purple-300">
            {notifications.data!.slice(0, 8).map((n) => (
              <li key={n.id} className="truncate">
                • {n.title || n.body}
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  );
}

function SchoolsPanel() {
  const queryClient = useQueryClient();
  const schools = useQuery({ queryKey: adminKeys.platformInstitutions, queryFn: adminApi.platformInstitutions });
  const refresh = () => queryClient.invalidateQueries({ queryKey: adminKeys.platformInstitutions });
  const approve = useMutation({ mutationFn: adminApi.approveInstitution, onSuccess: refresh });
  const suspend = useMutation({
    mutationFn: ({ id, reason }: { id: number; reason: string }) => adminApi.suspendInstitution(id, reason),
    onSuccess: refresh,
  });
  const reactivate = useMutation({ mutationFn: adminApi.reactivateInstitution, onSuccess: refresh });
  return (
    <Card title={`Schools${schools.data ? ` (${schools.data.length})` : ''}`}>
      {schools.isLoading ? (
        <LoadingState />
      ) : schools.isError ? (
        <Alert tone="error">Could not load schools.</Alert>
      ) : (schools.data ?? []).length === 0 ? (
        <p className="text-sm text-purple-300">No schools registered yet.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-purple-200">
            <thead>
              <tr className="border-b border-white/10 text-left text-purple-300">
                {['School', 'County', 'Status', 'Users', 'Actions'].map((h) => (
                  <th key={h} scope="col" className="p-2">
                    {h}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {schools.data!.map((s) => (
                <tr key={s.id} className="border-b border-white/5">
                  <td className="p-2">
                    <div>{s.name}</div>
                    <div className="text-xs text-purple-400">{s.contactEmail ?? '—'}</div>
                  </td>
                  <td className="p-2">{s.county ?? '—'}</td>
                  <td className="p-2">
                    <Badge
                      tone={
                        s.status === 'APPROVED' ? 'success' : s.status === 'PENDING_APPROVAL' ? 'warning' : 'danger'
                      }
                    >
                      {s.status}
                    </Badge>
                  </td>
                  <td className="p-2">
                    {s.userCount ?? 0} ({s.learnerCount ?? 0} learners)
                  </td>
                  <td className="space-x-2 p-2">
                    {s.status !== 'APPROVED' && (
                      <Button size="sm" onClick={() => approve.mutate(s.id)}>
                        Approve
                      </Button>
                    )}
                    {s.status === 'APPROVED' && (
                      <Button
                        size="sm"
                        variant="ghost"
                        onClick={() => {
                          const reason = window.prompt('Suspend reason') ?? '';
                          if (reason !== null) suspend.mutate({ id: s.id, reason });
                        }}
                      >
                        Suspend
                      </Button>
                    )}
                    {s.status === 'SUSPENDED' && (
                      <Button size="sm" variant="ghost" onClick={() => reactivate.mutate(s.id)}>
                        Reactivate
                      </Button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
}

function UsersPanel() {
  const [q, setQ] = useState('');
  const [role, setRole] = useState('');
  const queryClient = useQueryClient();
  const users = useQuery({
    queryKey: adminKeys.platformUsers(q, role),
    queryFn: () => adminApi.platformUsers({ q: q || undefined, role: role || undefined, size: 50 }),
  });
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['admin', 'platform', 'users'] });
  const setActive = useMutation({
    mutationFn: ({ id, active }: { id: number; active: boolean }) => adminApi.setUserActive(id, active),
    onSuccess: refresh,
  });
  const revoke = useMutation({ mutationFn: adminApi.revokeUserSessions, onSuccess: refresh });
  return (
    <Card
      title={`Users${users.data ? ` (${users.data.total})` : ''}`}
      actions={
        <div className="flex gap-2">
          <input
            aria-label="Search users"
            placeholder="Search name or email"
            value={q}
            onChange={(e) => setQ(e.target.value)}
            className={inputClass}
          />
          <Select
            aria-label="Role"
            value={role}
            onChange={(e) => setRole(e.target.value)}
            className="w-auto py-1.5 text-sm"
          >
            <option value="">All roles</option>
            {['STUDENT', 'TEACHER', 'GUARDIAN', 'SCHOOL_ADMIN', 'ADMIN'].map((r) => (
              <option key={r} value={r}>
                {r}
              </option>
            ))}
          </Select>
        </div>
      }
    >
      {users.isLoading ? (
        <LoadingState />
      ) : (users.data?.content ?? []).length === 0 ? (
        <p className="text-sm text-purple-300">No users match.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-purple-200">
            <thead>
              <tr className="border-b border-white/10 text-left text-purple-300">
                {['Name', 'Email', 'Role', 'School', 'Status', 'Actions'].map((h) => (
                  <th key={h} scope="col" className="p-2">
                    {h}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {users.data!.content.map((u) => (
                <tr key={u.id} className="border-b border-white/5">
                  <td className="p-2">{u.name}</td>
                  <td className="p-2">{u.email}</td>
                  <td className="p-2">{u.role}</td>
                  <td className="p-2">{u.institutionId ?? '—'}</td>
                  <td className="p-2">
                    <Badge tone={u.active ? 'success' : 'danger'}>{u.active ? 'Active' : 'Suspended'}</Badge>
                  </td>
                  <td className="space-x-2 p-2">
                    <Button size="sm" variant="ghost" onClick={() => setActive.mutate({ id: u.id, active: !u.active })}>
                      {u.active ? 'Suspend' : 'Activate'}
                    </Button>
                    <Button size="sm" variant="ghost" onClick={() => revoke.mutate(u.id)}>
                      Revoke sessions
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
}

function AiUsagePanel() {
  const [from, setFrom] = useState(() => new Date(Date.now() - 30 * 86400000).toISOString().slice(0, 10));
  const [to, setTo] = useState(() => new Date().toISOString().slice(0, 10));
  const [provider, setProvider] = useState('');
  const [model, setModel] = useState('');
  const [institutionId, setInstitutionId] = useState('');
  const [quotaSchool, setQuotaSchool] = useState('global');
  const [dailyLimit, setDailyLimit] = useState('');
  const [monthlyTokens, setMonthlyTokens] = useState('');
  const queryClient = useQueryClient();
  const filters = {
    from,
    to,
    provider: provider || undefined,
    model: model || undefined,
    institutionId: institutionId ? Number(institutionId) : undefined,
  };
  const usage = useQuery({ queryKey: adminKeys.aiUsage(filters), queryFn: () => adminApi.aiUsage(filters) });
  const setQuota = useMutation({
    mutationFn: () =>
      adminApi.setAiQuota(quotaSchool === 'global' ? 'global' : Number(quotaSchool), {
        dailyRequestLimit: dailyLimit ? Number(dailyLimit) : null,
        monthlyTokenLimit: monthlyTokens ? Number(monthlyTokens) : null,
      }),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin', 'ai-usage'] }),
  });
  const t = usage.data?.totals;
  const maxRequests = Math.max(1, ...(usage.data?.overTime ?? []).map((d) => d.requests));
  return (
    <div className="space-y-6">
      <Card
        title="AI usage filters"
        actions={
          <div className="flex flex-wrap gap-2">
            <input
              aria-label="From date"
              type="date"
              value={from}
              onChange={(e) => setFrom(e.target.value)}
              className={inputClass}
            />
            <input
              aria-label="To date"
              type="date"
              value={to}
              onChange={(e) => setTo(e.target.value)}
              className={inputClass}
            />
            <input
              aria-label="Provider filter"
              placeholder="Provider"
              value={provider}
              onChange={(e) => setProvider(e.target.value)}
              className={inputClass}
            />
            <input
              aria-label="Model filter"
              placeholder="Model"
              value={model}
              onChange={(e) => setModel(e.target.value)}
              className={inputClass}
            />
            <input
              aria-label="School filter"
              placeholder="School ID"
              value={institutionId}
              onChange={(e) => setInstitutionId(e.target.value)}
              className={inputClass}
            />
          </div>
        }
      >
        {usage.isLoading ? (
          <LoadingState />
        ) : usage.isError || !t ? (
          <Alert tone="error">Could not load AI usage.</Alert>
        ) : (
          <div className="space-y-4">
            <div className="grid grid-cols-2 gap-3 md:grid-cols-4">
              <Kpi icon={<span />} label="Total requests" value={t.totalRequests} />
              <Kpi icon={<span />} label="Successful" value={t.successful} />
              <Kpi icon={<span />} label="Failed" value={t.failed} />
              <Kpi icon={<span />} label="Timeouts" value={t.timeouts} />
              <Kpi icon={<span />} label="Rate limits" value={t.rateLimits} />
              <Kpi icon={<span />} label="Avg latency (ms)" value={t.avgLatencyMs ?? '—'} />
              <Kpi icon={<span />} label="Total tokens" value={t.totalTokens ?? 'Not reported'} />
              <Kpi
                icon={<span />}
                label="Estimated cost (USD)"
                value={t.estimatedCostUsd != null ? `$${t.estimatedCostUsd.toFixed(4)}` : 'Not configured'}
              />
            </div>
            <p className="text-xs text-purple-400">
              Costs are estimates based on configured pricing, not provider invoices. {t.usageUnreportedRequests}{' '}
              request(s) had no provider usage metadata; {t.unpricedRequests} reported request(s) had no configured
              price.
            </p>
            {(usage.data?.unusualConsumption ?? []).length > 0 && (
              <Alert tone="warning">
                <strong>Unusual consumption indicators:</strong>
                <ul className="mt-1 list-disc pl-5 text-sm">
                  {usage.data!.unusualConsumption.map((u, i) => (
                    <li key={i}>
                      School {u.institutionId ?? 'global'}: {u.reason} (today {u.today}
                      {u.baselineAverage != null ? `, average ${u.baselineAverage.toFixed(1)}` : ''})
                    </li>
                  ))}
                </ul>
              </Alert>
            )}
            <div>
              <h3 className="mb-2 text-sm font-semibold text-purple-100">Requests over time</h3>
              {(usage.data?.overTime ?? []).length === 0 ? (
                <p className="text-sm text-purple-300">No AI calls recorded in this range.</p>
              ) : (
                <div
                  className="flex h-32 items-end gap-1 overflow-x-auto"
                  role="img"
                  aria-label="AI requests over time bar chart"
                >
                  {usage.data!.overTime.map((d) => (
                    <div
                      key={d.date}
                      className="flex min-w-[18px] flex-1 flex-col items-center"
                      title={`${d.date}: ${d.requests} requests, ${d.failed} failed`}
                    >
                      <div
                        className="w-full rounded-t bg-purple-500"
                        style={{ height: `${Math.max(2, (d.requests / maxRequests) * 100)}%` }}
                      />
                      <span className="mt-1 hidden text-xs text-purple-400 md:block">{d.date.slice(5)}</span>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </div>
        )}
      </Card>
      {usage.data && (
        <div className="grid gap-4 lg:grid-cols-2">
          <Card title="By model">
            <table className="w-full text-sm text-purple-200">
              <thead>
                <tr className="border-b border-white/10 text-left text-purple-300">
                  {['Provider', 'Model', 'Requests', 'Failed', 'Tokens in/out', 'Avg ms', 'Est. cost'].map((h) => (
                    <th key={h} scope="col" className="p-1.5">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {usage.data.byModel.map((m, i) => (
                  <tr key={i} className="border-b border-white/5">
                    <td className="p-1.5">{m.provider}</td>
                    <td className="p-1.5">{m.model}</td>
                    <td className="p-1.5">{m.requests}</td>
                    <td className="p-1.5">{m.failed}</td>
                    <td className="p-1.5">
                      {m.inputTokens ?? '—'}/{m.outputTokens ?? '—'}
                    </td>
                    <td className="p-1.5">{m.avgLatencyMs ?? '—'}</td>
                    <td className="p-1.5">{m.estimatedCostUsd != null ? `$${m.estimatedCostUsd.toFixed(4)}` : '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Card>
          <Card title="By school">
            <table className="w-full text-sm text-purple-200">
              <thead>
                <tr className="border-b border-white/10 text-left text-purple-300">
                  {['School', 'Requests', 'Failed', 'Tokens in/out', 'Est. cost'].map((h) => (
                    <th key={h} scope="col" className="p-1.5">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {usage.data.bySchool.map((s, i) => (
                  <tr key={i} className="border-b border-white/5">
                    <td className="p-1.5">{s.institutionId ?? 'Independent / platform'}</td>
                    <td className="p-1.5">{s.requests}</td>
                    <td className="p-1.5">{s.failed}</td>
                    <td className="p-1.5">
                      {s.inputTokens ?? '—'}/{s.outputTokens ?? '—'}
                    </td>
                    <td className="p-1.5">{s.estimatedCostUsd != null ? `$${s.estimatedCostUsd.toFixed(4)}` : '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Card>
          <Card title="By module">
            <table className="w-full text-sm text-purple-200">
              <thead>
                <tr className="border-b border-white/10 text-left text-purple-300">
                  {['Module', 'Requests', 'Failed', 'Avg ms'].map((h) => (
                    <th key={h} scope="col" className="p-1.5">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {usage.data.byModule.map((m, i) => (
                  <tr key={i} className="border-b border-white/5">
                    <td className="p-1.5">{m.module}</td>
                    <td className="p-1.5">{m.requests}</td>
                    <td className="p-1.5">{m.failed}</td>
                    <td className="p-1.5">{m.avgLatencyMs ?? '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Card>
          <Card title="Usage quotas">
            <div className="mb-3 flex flex-wrap gap-2">
              <input
                aria-label="Quota school"
                placeholder="School ID or global"
                value={quotaSchool}
                onChange={(e) => setQuotaSchool(e.target.value)}
                className={inputClass}
              />
              <input
                aria-label="Daily request limit"
                placeholder="Daily requests"
                value={dailyLimit}
                onChange={(e) => setDailyLimit(e.target.value)}
                className={inputClass}
              />
              <input
                aria-label="Monthly token limit"
                placeholder="Monthly tokens"
                value={monthlyTokens}
                onChange={(e) => setMonthlyTokens(e.target.value)}
                className={inputClass}
              />
              <Button size="sm" onClick={() => setQuota.mutate()}>
                Save quota
              </Button>
            </div>
            {(usage.data.quotas ?? []).length === 0 ? (
              <p className="text-sm text-purple-300">No quotas configured (unlimited).</p>
            ) : (
              <ul className="space-y-1 text-sm text-purple-200">
                {usage.data.quotas.map((q) => (
                  <li key={q.institutionId ?? 'global'}>
                    {q.institutionId != null ? `School ${q.institutionId}` : 'Global'}: daily{' '}
                    {q.dailyRequestLimit ?? '∞'} requests, monthly {q.monthlyTokenLimit ?? '∞'} tokens
                  </li>
                ))}
              </ul>
            )}
          </Card>
        </div>
      )}
    </div>
  );
}

function PaymentsPanel() {
  const [status, setStatus] = useState('OPEN');
  const queryClient = useQueryClient();
  const events = useQuery({
    queryKey: adminKeys.reconciliation(status),
    queryFn: () => adminApi.reconciliation(status),
  });
  const failed = useQuery({ queryKey: ['admin', 'failed-payments'], queryFn: () => adminApi.failedPayments() });
  const resolve = useMutation({
    mutationFn: ({ id, target, note }: { id: number; target: string; note: string }) =>
      adminApi.resolveReconciliation(id, target, note),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin', 'reconciliation'] }),
  });
  return (
    <div className="space-y-6">
      <Card
        title="Payment reconciliation queue"
        actions={
          <Select
            aria-label="Event status"
            value={status}
            onChange={(e) => setStatus(e.target.value)}
            className="w-auto py-1.5 text-sm"
          >
            {['OPEN', 'RESOLVED', 'IGNORED'].map((s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </Select>
        }
      >
        <p className="mb-3 text-xs text-purple-400">
          Unknown or mismatched callbacks are evidence only; resolving an item never credits a payment automatically.
        </p>
        {events.isLoading ? (
          <LoadingState />
        ) : (events.data ?? []).length === 0 ? (
          <p className="text-sm text-purple-300">No reconciliation items.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm text-purple-200">
              <thead>
                <tr className="border-b border-white/10 text-left text-purple-300">
                  {['When', 'Reason', 'Checkout ID', 'Amount', 'Detail', 'Status', 'Actions'].map((h) => (
                    <th key={h} scope="col" className="p-2">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {events.data!.map((e) => (
                  <tr key={e.id} className="border-b border-white/5 align-top">
                    <td className="whitespace-nowrap p-2">{formatDateTime(e.createdAt)}</td>
                    <td className="p-2 font-mono text-xs">{e.reason}</td>
                    <td className="p-2 font-mono text-xs">{e.checkoutRequestId ?? '—'}</td>
                    <td className="p-2">{e.amount ?? '—'}</td>
                    <td className="max-w-xs break-words p-2 text-xs text-purple-300">{e.detail ?? ''}</td>
                    <td className="p-2">
                      <Badge tone={e.status === 'OPEN' ? 'warning' : 'success'}>{e.status}</Badge>
                    </td>
                    <td className="space-x-2 p-2">
                      {e.status === 'OPEN' && (
                        <>
                          <Button
                            size="sm"
                            onClick={() => {
                              const note = window.prompt('Resolution note') ?? '';
                              resolve.mutate({ id: e.id, target: 'RESOLVED', note });
                            }}
                          >
                            Resolve
                          </Button>
                          <Button
                            size="sm"
                            variant="ghost"
                            onClick={() => {
                              const note = window.prompt('Ignore reason') ?? '';
                              resolve.mutate({ id: e.id, target: 'IGNORED', note });
                            }}
                          >
                            Ignore
                          </Button>
                        </>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
      <Card title="Failed / review payment transactions">
        {failed.isLoading ? (
          <LoadingState />
        ) : (failed.data ?? []).length === 0 ? (
          <p className="text-sm text-purple-300">No failed or review transactions.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm text-purple-200">
              <thead>
                <tr className="border-b border-white/10 text-left text-purple-300">
                  {['When', 'Checkout ID', 'Phone', 'Amount', 'Reference', 'Status', 'Reason', 'Attempts'].map((h) => (
                    <th key={h} scope="col" className="p-2">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {failed.data!.map((p) => (
                  <tr key={p.id} className="border-b border-white/5">
                    <td className="whitespace-nowrap p-2">{formatDateTime(p.createdAt)}</td>
                    <td className="p-2 font-mono text-xs">{p.checkoutRequestId ?? '—'}</td>
                    <td className="p-2">{p.phoneMasked}</td>
                    <td className="p-2">{p.amount}</td>
                    <td className="p-2">{p.reference}</td>
                    <td className="p-2">
                      <Badge tone="warning">{p.status}</Badge>
                    </td>
                    <td className="max-w-xs break-words p-2 text-xs text-purple-300">{p.resultDesc ?? ''}</td>
                    <td className="p-2">{p.verificationAttempts}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  );
}

function DeliveriesPanel() {
  const [channel, setChannel] = useState('ALL');
  const [status, setStatus] = useState('');
  const queryClient = useQueryClient();
  const rows = useQuery({
    queryKey: adminKeys.deliveries(channel, status),
    queryFn: () => adminApi.deliveries(channel, status || undefined),
  });
  const retry = useMutation({
    mutationFn: adminApi.retrySmsDelivery,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['admin', 'deliveries'] }),
  });
  return (
    <Card
      title="Notification deliveries"
      actions={
        <div className="flex gap-2">
          <Select
            aria-label="Channel"
            value={channel}
            onChange={(e) => setChannel(e.target.value)}
            className="w-auto py-1.5 text-sm"
          >
            {['ALL', 'SMS', 'EMAIL'].map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </Select>
          <Select
            aria-label="Delivery status"
            value={status}
            onChange={(e) => setStatus(e.target.value)}
            className="w-auto py-1.5 text-sm"
          >
            <option value="">All statuses</option>
            {['QUEUED', 'SUBMITTED', 'DELIVERED', 'FAILED', 'UNKNOWN', 'SENT'].map((s) => (
              <option key={s} value={s}>
                {s}
              </option>
            ))}
          </Select>
        </div>
      }
    >
      <p className="mb-3 text-xs text-purple-400">
        Recipient addresses and phone numbers are masked. Failed records are kept for diagnosis.
      </p>
      {rows.isLoading ? (
        <LoadingState />
      ) : (rows.data ?? []).length === 0 ? (
        <p className="text-sm text-purple-300">No delivery records.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-purple-200">
            <thead>
              <tr className="border-b border-white/10 text-left text-purple-300">
                {['When', 'Channel', 'Recipient', 'Preview', 'Status', 'Attempts', 'Error', 'Actions'].map((h) => (
                  <th key={h} scope="col" className="p-2">
                    {h}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {rows.data!.map((d) => (
                <tr key={`${d.channel}-${d.id}`} className="border-b border-white/5 align-top">
                  <td className="whitespace-nowrap p-2">{formatDateTime(d.createdAt)}</td>
                  <td className="p-2">{d.channel}</td>
                  <td className="p-2">{d.recipientMasked}</td>
                  <td className="max-w-xs truncate p-2 text-xs text-purple-300">{d.preview}</td>
                  <td className="p-2">
                    <Badge
                      tone={
                        d.status === 'DELIVERED' || d.status === 'SENT' || d.status === 'SUBMITTED'
                          ? 'success'
                          : d.status === 'FAILED'
                            ? 'danger'
                            : 'warning'
                      }
                    >
                      {d.status}
                    </Badge>
                  </td>
                  <td className="p-2">
                    {d.attempts}
                    {d.maxAttempts ? `/${d.maxAttempts}` : ''}
                  </td>
                  <td className="max-w-[16rem] break-words p-2 text-xs text-purple-300">
                    {d.errorCategory ?? ''} {d.lastError ?? ''}
                  </td>
                  <td className="p-2">
                    {d.channel === 'SMS' && d.status !== 'DELIVERED' && d.status !== 'SUBMITTED' && (
                      <Button size="sm" variant="ghost" onClick={() => retry.mutate(d.id)}>
                        Retry
                      </Button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
}

function OperationsPanel() {
  const [orphanReport, setOrphanReport] = useState<{
    dryRun: boolean;
    scanned: number;
    referenced: number;
    deleted: number;
    orphans: Array<{ key: string }>;
  } | null>(null);
  const integrations = useQuery({ queryKey: adminKeys.integrations, queryFn: adminApi.integrations });
  const backups = useQuery({ queryKey: adminKeys.backups, queryFn: adminApi.backupStatus, refetchInterval: 60_000 });
  const scan = useMutation({
    mutationFn: (dryRun: boolean) => adminApi.storageOrphans(dryRun),
    onSuccess: (data) => setOrphanReport(data),
  });
  return (
    <div className="space-y-6">
      <Card title="Integration health">
        {integrations.isLoading ? (
          <LoadingState />
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm text-purple-200">
              <thead>
                <tr className="border-b border-white/10 text-left text-purple-300">
                  {['Integration', 'Selector', 'Status', 'Notes'].map((h) => (
                    <th key={h} scope="col" className="p-2">
                      {h}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {(integrations.data ?? []).map((i) => (
                  <tr key={i.name} className="border-b border-white/5 align-top">
                    <td className="p-2">{i.name}</td>
                    <td className="p-2 font-mono text-xs">{i.selector}</td>
                    <td className="p-2">
                      <Badge tone={i.status === 'CONFIGURED' ? 'success' : i.status === 'MOCK' ? 'warning' : 'danger'}>
                        {i.status}
                      </Badge>
                    </td>
                    <td className="max-w-md break-words p-2 text-xs text-purple-300">{i.notes}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
      <Card title="Backup status">
        {backups.isLoading ? (
          <LoadingState />
        ) : backups.isError || !backups.data ? (
          <Alert tone="error">Could not read backup status.</Alert>
        ) : (
          <div className="space-y-3">
            <Alert
              tone={backups.data.status === 'OK' ? 'success' : backups.data.status === 'MISSING' ? 'error' : 'warning'}
            >
              Backup status: <strong>{backups.data.status}</strong>
              {backups.data.latestBackupAt ? ` · latest ${formatDateTime(backups.data.latestBackupAt)}` : ''}
            </Alert>
            <p className="text-xs text-purple-400">{backups.data.retentionNote}</p>
            {backups.data.backups.length === 0 ? (
              <p className="text-sm text-purple-300">
                No database dump files found in the configured backup directory.
              </p>
            ) : (
              <table className="w-full text-sm text-purple-200">
                <thead>
                  <tr className="border-b border-white/10 text-left text-purple-300">
                    {['File', 'Size', 'Modified', 'Checksum'].map((h) => (
                      <th key={h} scope="col" className="p-2">
                        {h}
                      </th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {backups.data.backups.map((b) => (
                    <tr key={b.fileName} className="border-b border-white/5">
                      <td className="p-2 font-mono text-xs">{b.fileName}</td>
                      <td className="p-2">{Math.round(b.sizeBytes / 1024)} KB</td>
                      <td className="p-2">{formatDateTime(b.modifiedAt)}</td>
                      <td className="p-2">
                        {b.checksumVerified === true
                          ? 'Verified'
                          : b.checksumVerified === false
                            ? 'MISMATCH'
                            : 'No checksum file'}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        )}
      </Card>
      <Card
        title="Storage orphan check"
        actions={
          <div className="space-x-2">
            <Button size="sm" variant="ghost" onClick={() => scan.mutate(true)}>
              Scan (dry run)
            </Button>
            <Button
              size="sm"
              variant="ghost"
              onClick={() => {
                if (window.confirm('Delete unreferenced objects older than 24 hours? This cannot be undone.'))
                  scan.mutate(false);
              }}
            >
              Delete orphans
            </Button>
          </div>
        }
      >
        <p className="text-sm text-purple-300">
          Objects not referenced by any content row are detected after a 24-hour grace period.
        </p>
        {orphanReport && (
          <div className="mt-3 text-sm text-purple-200">
            {orphanReport.dryRun ? 'Dry run' : `Deleted ${orphanReport.deleted}`}: scanned {orphanReport.scanned},
            referenced {orphanReport.referenced}, orphans {orphanReport.orphans.length}.
            {orphanReport.orphans.length > 0 && (
              <ul className="mt-2 list-disc pl-5 text-xs text-purple-300">
                {orphanReport.orphans.slice(0, 20).map((o) => (
                  <li key={o.key}>{o.key}</li>
                ))}
              </ul>
            )}
          </div>
        )}
      </Card>
    </div>
  );
}

function AuditLog() {
  const [category, setCategory] = useState('');
  const audit = useQuery({ queryKey: adminKeys.audit(category), queryFn: () => adminApi.audit(category) });
  return (
    <Card
      title="Recent activity"
      actions={
        <Select
          aria-label="Category"
          value={category}
          onChange={(e) => setCategory(e.target.value)}
          className="w-auto py-1.5 text-sm"
        >
          {AUDIT_CATEGORIES.map((c) => (
            <option key={c} value={c}>
              {c || 'All categories'}
            </option>
          ))}
        </Select>
      }
    >
      {audit.isLoading ? (
        <LoadingState />
      ) : audit.isError ? (
        <Alert tone="error">Could not load the audit log.</Alert>
      ) : (audit.data ?? []).length === 0 ? (
        <p className="text-sm text-purple-300">No entries.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-purple-200">
            <thead>
              <tr className="border-b border-white/10 text-left text-purple-300">
                {['When', 'Action', 'Category', 'User', 'Detail', 'Result'].map((h) => (
                  <th key={h} scope="col" className="p-2">
                    {h}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {audit.data!.map((a) => (
                <tr key={a.id} className="border-b border-white/5 align-top">
                  <td className="whitespace-nowrap p-2">{formatDateTime(a.createdAt)}</td>
                  <td className="p-2 font-mono text-xs">{a.action}</td>
                  <td className="p-2">{a.category}</td>
                  <td className="p-2">{a.userId ?? '—'}</td>
                  <td className="max-w-xs break-words p-2 text-xs text-purple-300">{a.detail ?? ''}</td>
                  <td className="p-2">
                    {a.success ? <Badge tone="success">OK</Badge> : <Badge tone="danger">Failed</Badge>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
}

function FeatureFlags() {
  const queryClient = useQueryClient();
  const flags = useQuery({ queryKey: adminKeys.flags, queryFn: adminApi.flags });
  const refresh = () => queryClient.invalidateQueries({ queryKey: adminKeys.flags });
  const set = useMutation({
    mutationFn: ({ name, enabled }: { name: string; enabled: boolean }) => adminApi.setFlag(name, enabled),
    onSuccess: refresh,
  });
  const clear = useMutation({ mutationFn: adminApi.clearFlag, onSuccess: refresh });
  const entries = Object.entries(flags.data ?? {}).sort(([a], [b]) => a.localeCompare(b));

  return (
    <Card title="Feature flags">
      <p className="mb-4 text-sm text-purple-300">
        Overrides apply immediately and last until the backend restarts. “Reset” returns a flag to its configured value.
      </p>
      {flags.isLoading ? (
        <LoadingState />
      ) : entries.length === 0 ? (
        <p className="text-sm text-purple-300">No feature flags are configured.</p>
      ) : (
        <ul className="divide-y divide-white/10">
          {entries.map(([name, flag]) => (
            <li key={name} className="flex flex-wrap items-center justify-between gap-3 py-3">
              <div>
                <p className="font-mono text-sm text-purple-100">{name}</p>
                {flag.config?.description && <p className="text-xs text-purple-300">{flag.config.description}</p>}
                {flag.runtimeOverride != null && (
                  <Badge tone="warning" className="mt-1">
                    Overridden
                  </Badge>
                )}
              </div>
              <div className="flex items-center gap-3">
                {flag.runtimeOverride != null && (
                  <Button size="sm" variant="ghost" onClick={() => clear.mutate(name)}>
                    Reset
                  </Button>
                )}
                <Switch label={name} checked={flag.enabled} onChange={(enabled) => set.mutate({ name, enabled })} />
              </div>
            </li>
          ))}
        </ul>
      )}
    </Card>
  );
}

function SystemHealthPanel() {
  const health = useQuery({ queryKey: adminKeys.health, queryFn: adminApi.health, refetchInterval: 30_000 });
  if (health.isLoading) return <LoadingState />;
  if (!health.data) return <Alert tone="error">Could not reach the health endpoint.</Alert>;
  const h = health.data;
  const circuits = Object.entries(h.circuits ?? {});
  return (
    <div className="space-y-4">
      <Alert tone={h.status === 'HEALTHY' ? 'success' : h.status === 'WARNING' ? 'warning' : 'error'}>
        System status: <strong>{h.status}</strong> · checked {formatDateTime(h.timestamp)}
      </Alert>
      <Card title="Components">
        <ul className="space-y-2 text-sm text-purple-200">
          <li className="flex justify-between">
            <span>Database</span>
            {h.database.healthy ? <Badge tone="success">Healthy</Badge> : <Badge tone="danger">Down</Badge>}
          </li>
          {circuits.map(([name, c]) => (
            <li key={name} className="flex justify-between">
              <span>
                {name} <span className="text-xs text-purple-400">({c.failures} recent failures)</span>
              </span>
              <Badge tone={c.state === 'CLOSED' ? 'success' : c.state === 'OPEN' ? 'danger' : 'warning'}>
                {c.state}
              </Badge>
            </li>
          ))}
        </ul>
      </Card>
    </div>
  );
}

function Waitlist() {
  const list = useQuery({ queryKey: adminKeys.waitlist, queryFn: adminApi.waitlist });
  return (
    <Card title={`Waitlist${list.data ? ` (${list.data.total})` : ''}`}>
      {list.isLoading ? (
        <LoadingState />
      ) : (list.data?.data ?? []).length === 0 ? (
        <p className="text-sm text-purple-300">Nobody has joined the waitlist yet.</p>
      ) : (
        <div className="overflow-x-auto">
          <table className="w-full text-sm text-purple-200">
            <thead>
              <tr className="border-b border-white/10 text-left text-purple-300">
                {['Name', 'Email', 'Role', 'School', 'Joined'].map((h) => (
                  <th key={h} scope="col" className="p-2">
                    {h}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {list.data!.data.map((w) => (
                <tr key={w.id} className="border-b border-white/5">
                  <td className="p-2">{w.name}</td>
                  <td className="p-2">{w.email}</td>
                  <td className="p-2">{w.role}</td>
                  <td className="p-2">{w.school ?? '—'}</td>
                  <td className="whitespace-nowrap p-2">{formatDateTime(w.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </Card>
  );
}

export default function PlatformAdminScreen() {
  const [tab, setTab] = useState<Tab>('overview');
  // Client-side role guard (sprint 3): the backend enforces ADMIN on every
  // request; returning early keeps every tab's requests from firing for
  // other roles.
  const { user, loading: authLoading } = useAuth();
  if (authLoading) return <LoadingState />;
  if (user?.role !== 'ADMIN') {
    return (
      <EmptyState
        title="Platform Administration"
        description="You are not authorized to view this page."
        action={
          <a href="/admin" className="underline">
            Return to your dashboard
          </a>
        }
      />
    );
  }
  return (
    <div className="space-y-6">
      <PageHeader title="Platform Administration" description="Platform-wide data, configuration and health." />
      <Tabs id="platform" label="Platform sections" tabs={TABS} value={tab} onChange={setTab}>
        {tab === 'overview' && <Overview />}
        {tab === 'schools' && <SchoolsPanel />}
        {tab === 'users' && <UsersPanel />}
        {tab === 'ai' && <AiUsagePanel />}
        {tab === 'payments' && <PaymentsPanel />}
        {tab === 'deliveries' && <DeliveriesPanel />}
        {tab === 'ops' && <OperationsPanel />}
        {tab === 'audit' && <AuditLog />}
        {tab === 'flags' && <FeatureFlags />}
        {tab === 'health' && <SystemHealthPanel />}
        {tab === 'waitlist' && <Waitlist />}
      </Tabs>
    </div>
  );
}
