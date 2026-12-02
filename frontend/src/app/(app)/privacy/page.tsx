import type { Metadata } from 'next';
import PrivacyScreen from '@/features/privacy/screens/PrivacyScreen';

export const metadata: Metadata = { title: 'Privacy & data' };

export default function Page() {
  return <PrivacyScreen />;
}
