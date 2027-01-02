import type { Metadata } from 'next';
import FamilyPlanScreen from '@/features/billing/screens/FamilyPlanScreen';

export const metadata: Metadata = { title: 'Family plan' };

export default function Page() {
  return <FamilyPlanScreen />;
}
