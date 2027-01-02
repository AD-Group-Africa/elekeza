import type { Metadata } from 'next';
import TwoStepScreen from '@/features/account/screens/TwoStepScreen';

export const metadata: Metadata = { title: 'Two-step sign-in' };

export default function Page() {
  return <TwoStepScreen />;
}
