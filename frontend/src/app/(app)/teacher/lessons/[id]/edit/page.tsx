import type { Metadata } from 'next';
import LessonEditScreen from '@/features/lessons/screens/LessonEditScreen';

export const metadata: Metadata = { title: 'Edit lesson' };

export default function Page() {
  return <LessonEditScreen />;
}
