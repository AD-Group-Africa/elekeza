import { useQuery } from '@tanstack/react-query';
import { apiClient } from '@/lib/api';

export type SectionBody = string | { text?: string; content?: string };

export interface LessonSection {
  heading?: string;
  body: SectionBody;
}

/** GET /api/content/lessons/{id} — the lesson page payload. */
export interface Lesson {
  id?: number;
  title?: string;
  status?: string;
  sections?: LessonSection[];
  keyTerms?: Record<string, string>;
  /** For a learner: open in the version written for them. */
  tailored?: boolean;
}

/** GET /api/content/list — the signed-in teacher's lessons. */
export interface LessonListItem {
  id: number;
  title: string;
  status: 'READY' | 'PROCESSING' | 'UPLOADING' | 'FAILED' | string;
  /** Linked curriculum objective; 0 or missing = not linked. */
  objectiveId?: number;
  /** A teacher confirmed it is correct. Only these can be assigned. */
  reviewed?: boolean;
}

export interface UploadResult {
  lessonId?: number;
  adapted?: boolean;
  message?: string;
}

/** GET /api/teacher/assignments — one lesson assigned to one learner. */
export interface LessonAssignment {
  id: number;
  contentId: number;
  lessonTitle: string;
  studentId: number;
  studentName: string;
  assignedAt: string;
  status: 'ASSIGNED' | 'IN_PROGRESS' | 'COMPLETED' | string;
  score: number | null;
}

/** GET /api/content/lessons/{id}/adapted — the lesson rewritten for the learner. */
export interface AdaptedLesson {
  contentId: number;
  lessonTitle: string;
  code: AdaptationCode;
  label: string;
  text: string;
  source: string;
  cached: boolean;
  originalAvailable: boolean;
  aiWritten?: boolean;
}

/** The parts of a lesson a teacher can correct. `correct` is a position in `options`, from 0. */
export interface LessonEdit {
  title: string;
  sections: Array<{ heading: string; body: string }>;
  keyTerms: Array<{ term: string; definition: string }>;
  questions: Array<{ text: string; options: string[]; correct: number; explanation: string }>;
}

/** GET/PUT /api/content/lessons/{id}/edit */
export interface EditableLesson {
  id: number;
  lesson: LessonEdit;
  /** True once a learner has opened the quiz; its questions then stay as they are. */
  quizLocked: boolean;
  reviewed: boolean;
}

/** GET /api/content/search */
export interface LessonSearchResults {
  results: Array<{ lessonId: number; title: string; snippet: string }>;
  /** False when the server matched words instead of meaning. */
  byMeaning: boolean;
}

export type AdaptationCode = 'original' | 'clearer' | 'step_by_step' | 'spaced' | 'detailed';

export const ADAPTATIONS: Array<{ code: AdaptationCode; label: string; hint: string }> = [
  { code: 'clearer', label: 'Clearer', hint: 'Short chunks, key words highlighted' },
  { code: 'step_by_step', label: 'Step by step', hint: 'One idea at a time, numbered' },
  { code: 'spaced', label: 'Spaced out', hint: 'One concept per section' },
  { code: 'detailed', label: 'More detail', hint: 'The full lesson, well organised' },
];

/** The version a lesson opens in: the learner's own style first, then their settings. null = as written. */
export function startingVersion(
  preferences: Record<string, { value: string; source: string } | undefined>,
  stepByStepLessons: boolean,
  tailored = false,
): AdaptationCode | null {
  const chosen = (key: string) => (preferences[key]?.source === 'SYSTEM' ? undefined : preferences[key]?.value);
  const style = chosen('explanationStyle');
  if (style === 'DETAILED') return 'detailed';
  if (style === 'EXAMPLE_FIRST') return 'clearer';
  if (stepByStepLessons) return 'step_by_step';
  if (chosen('density') === 'SPACIOUS') return 'spaced';
  return tailored ? 'clearer' : null;
}

export const lessonsApi = {
  get: (id: string | number) => apiClient.get<Lesson>(`/content/lessons/${id}`).then((r) => r.data),
  search: (q: string) => apiClient.get<LessonSearchResults>('/content/search', { params: { q } }).then((r) => r.data),
  getEdit: (id: string | number) => apiClient.get<EditableLesson>(`/content/lessons/${id}/edit`).then((r) => r.data),
  saveEdit: (id: string | number, lesson: LessonEdit) =>
    apiClient.put<EditableLesson>(`/content/lessons/${id}/edit`, lesson).then((r) => r.data),
  review: (id: string | number) => apiClient.post<EditableLesson>(`/content/${id}/review`, {}).then((r) => r.data),
  list: () => apiClient.get<LessonListItem[]>('/content/list').then((r) => r.data),
  adapted: (id: string | number, code: AdaptationCode) =>
    apiClient.get<AdaptedLesson>(`/content/lessons/${id}/adapted`, { params: { code } }).then((r) => r.data),
  feedback: (id: string | number, helpful: boolean, code: AdaptationCode) =>
    apiClient.post(`/content/lessons/${id}/feedback`, { helpful, code }),
  /** File lessons are titled with the file name by the backend. */
  uploadFile: (file: File) => {
    const form = new FormData();
    form.append('file', file);
    return apiClient.post<UploadResult>('/content/upload/file', form).then((r) => r.data);
  },
  uploadText: (title: string, text: string) =>
    apiClient.post<UploadResult>('/content/upload/text', { title, text }).then((r) => r.data),
  assignments: () => apiClient.get<LessonAssignment[]>('/teacher/assignments').then((r) => r.data),
  assign: (contentId: number, studentIds: number[]) =>
    apiClient.post('/teacher/content/assign', { contentId, studentIds }),
};

export const lessonKeys = {
  detail: (id: string | number) => ['lessons', 'detail', String(id)] as const,
  edit: (id: string | number) => ['lessons', 'edit', String(id)] as const,
  list: ['lessons', 'list'] as const,
  adapted: (id: string | number, code: string) => ['lessons', 'adapted', String(id), code] as const,
  assignments: ['lessons', 'assignments'] as const,
};

export const useLesson = (id: string | number | undefined) =>
  useQuery({
    queryKey: lessonKeys.detail(id ?? ''),
    queryFn: () => lessonsApi.get(id!),
    enabled: id !== undefined && id !== '',
  });

export const useLessonList = () => useQuery({ queryKey: lessonKeys.list, queryFn: lessonsApi.list });

/** Plain text of a section body (the API sends a string or an object). */
export function sectionText(body: SectionBody | undefined): string {
  if (!body) return '';
  return typeof body === 'string' ? body : body.text || body.content || '';
}

export const LESSON_STATUS_LABEL: Record<string, string> = {
  READY: 'Ready',
  PROCESSING: 'Being prepared',
  UPLOADING: 'Being prepared',
  FAILED: 'Not available yet',
};
