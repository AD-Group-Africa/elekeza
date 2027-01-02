import type { Metadata } from 'next';
import SchoolPlanScreen from '@/features/billing/screens/SchoolPlanScreen';

export const metadata: Metadata = { title: 'Subscription' };

export default function Page() {
  return <SchoolPlanScreen />;
}
