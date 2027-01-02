import type { Metadata } from 'next';
import BillingAdminScreen from '@/features/billing/screens/BillingAdminScreen';

export const metadata: Metadata = { title: 'Plans and payments' };

export default function Page() {
  return <BillingAdminScreen />;
}
