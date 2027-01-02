import type { Metadata } from 'next';
import HomeScreen from '@/features/home/screens/HomeScreen';

export const metadata: Metadata = {
  title: { absolute: 'Elekeza: lessons set out the way each child learns' },
  description:
    'Elekeza helps teachers in Kenya turn a lesson into clearer text, smaller steps or a calmer screen, and keeps parents and schools informed.',
};

export default function Page() {
  return <HomeScreen />;
}
