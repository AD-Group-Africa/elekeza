'use client';

import { useState } from 'react';
import { Button } from '@/components/ui';
import { ReceiptDialog } from '@/features/finance/components/ReceiptDialog';
import { formatDate, formatKes } from '@/lib/format';
import type { PlanPayment } from '../api';

/** Past payments, each with a receipt that can be printed. */
export function PaymentHistory({ payments, paidFor }: { payments: PlanPayment[]; paidFor: string }) {
  const [open, setOpen] = useState<PlanPayment | null>(null);
  if (payments.length === 0) return <p className="text-sm text-fg-muted">No payments yet.</p>;

  return (
    <>
      <ul className="divide-y divide-line">
        {payments.map((p) => (
          <li key={p.id} className="flex flex-wrap items-center justify-between gap-3 py-3">
            <span>
              <span className="font-semibold">{formatKes(p.amount)}</span>
              <span className="block text-sm text-fg-muted">
                {formatDate(p.paidAt)} · covers until {formatDate(p.paidUntil)}
              </span>
            </span>
            <Button variant="secondary" size="sm" onClick={() => setOpen(p)}>
              Receipt<span className="sr-only"> {p.receiptNumber}</span>
            </Button>
          </li>
        ))}
      </ul>
      {open && (
        <ReceiptDialog
          nameLabel="Paid for"
          receipt={{
            receiptNumber: open.receiptNumber,
            institutionName: 'Elekeza',
            learnerName: paidFor,
            amount: open.amount,
            method: 'M-Pesa',
            providerRef: open.mpesaReceipt,
            paidAt: open.paidAt ?? '',
            lines: [
              {
                chargeNumber: open.receiptNumber,
                feeItemName: `${open.planName} plan, ${formatDate(open.paidFrom)} to ${formatDate(open.paidUntil)}`,
                amount: open.amount,
                chargeStatusAfter: 'PAID',
              },
            ],
          }}
          onClose={() => setOpen(null)}
        />
      )}
    </>
  );
}
