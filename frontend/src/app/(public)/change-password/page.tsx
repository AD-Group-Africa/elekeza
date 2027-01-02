import type { Metadata } from 'next';
import ChangePasswordScreen from '@/features/auth/screens/ChangePasswordScreen';

export const metadata: Metadata = { title: 'Change password' };

export default function Page() {
  return <ChangePasswordScreen />;
}
