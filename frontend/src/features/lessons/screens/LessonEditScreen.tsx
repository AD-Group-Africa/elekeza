'use client';

/**
 * Lets a teacher correct a lesson the AI wrote: title, sections, key words and
 * quiz questions with their answers. Nothing is saved until "Save changes".
 */

import { useState } from 'react';
import { useParams } from 'next/navigation';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, Button, ButtonLink, Card, Field, LoadingState, PageHeader, TextInput, Textarea } from '@/components/ui';
import { ROUTES } from '@/config/routes';
import { getErrorMessage } from '@/lib/api';
import { lessonKeys, lessonsApi, type EditableLesson, type LessonEdit } from '../api';
import { LessonReview } from '../components/LessonReview';

const MAX_OPTIONS = 4;

/** A copy of `list` with the item at `index` changed. */
function changed<T>(list: T[], index: number, change: Partial<T>): T[] {
  return list.map((item, i) => (i === index ? { ...item, ...change } : item));
}
const without = <T,>(list: T[], index: number): T[] => list.filter((_, i) => i !== index);

function RemoveButton({ label, onClick }: { label: string; onClick: () => void }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={label}
      className="text-sm text-purple-300 underline hover:text-white"
    >
      Remove
    </button>
  );
}

function LessonForm({ loaded }: { loaded: EditableLesson }) {
  const queryClient = useQueryClient();
  const [lesson, setLesson] = useState<LessonEdit>(loaded.lesson);
  const [unsaved, setUnsaved] = useState(false);
  const [reviewed, setReviewed] = useState(loaded.reviewed);
  const save = useMutation({
    mutationFn: () => lessonsApi.saveEdit(loaded.id, lesson),
    onSuccess: async (saved) => {
      setLesson(saved.lesson);
      setUnsaved(false);
      queryClient.setQueryData(lessonKeys.edit(loaded.id), saved);
      await queryClient.invalidateQueries({ queryKey: lessonKeys.detail(loaded.id) });
      await queryClient.invalidateQueries({ queryKey: lessonKeys.list });
    },
  });
  const update = (change: Partial<LessonEdit>) => {
    save.reset(); // "Saved" must not stay on screen next to unsaved changes
    setUnsaved(true);
    setLesson((current) => ({ ...current, ...change }));
  };
  const { sections, keyTerms, questions } = lesson;

  return (
    <form
      className="space-y-6"
      onSubmit={(e) => {
        e.preventDefault();
        save.mutate();
      }}
      data-testid="lesson-edit-form"
    >
      <Card>
        <Field id="lesson-title" label="Title">
          <TextInput
            id="lesson-title"
            value={lesson.title}
            onChange={(e) => update({ title: e.target.value })}
            maxLength={255}
            required
          />
        </Field>
      </Card>

      <Card title="Lesson text">
        <div className="space-y-6">
          {sections.map((section, i) => (
            <div key={i} className="space-y-3">
              <Field id={`section-heading-${i}`} label={`Section ${i + 1} heading`}>
                <TextInput
                  id={`section-heading-${i}`}
                  value={section.heading}
                  onChange={(e) => update({ sections: changed(sections, i, { heading: e.target.value }) })}
                />
              </Field>
              <Field id={`section-body-${i}`} label={`Section ${i + 1} text`}>
                <Textarea
                  id={`section-body-${i}`}
                  rows={6}
                  value={section.body}
                  onChange={(e) => update({ sections: changed(sections, i, { body: e.target.value }) })}
                  required
                />
              </Field>
              {sections.length > 1 && (
                <RemoveButton
                  label={`Remove section ${i + 1}`}
                  onClick={() => update({ sections: without(sections, i) })}
                />
              )}
            </div>
          ))}
          <Button variant="secondary" onClick={() => update({ sections: [...sections, { heading: '', body: '' }] })}>
            Add a section
          </Button>
        </div>
      </Card>

      <Card title="Key words">
        <div className="space-y-4">
          {keyTerms.map((term, i) => (
            <div key={i} className="grid gap-3 sm:grid-cols-[1fr_2fr_auto] sm:items-end">
              <Field id={`term-${i}`} label={`Word ${i + 1}`}>
                <TextInput
                  id={`term-${i}`}
                  value={term.term}
                  onChange={(e) => update({ keyTerms: changed(keyTerms, i, { term: e.target.value }) })}
                  required
                />
              </Field>
              <Field id={`definition-${i}`} label="Meaning">
                <TextInput
                  id={`definition-${i}`}
                  value={term.definition}
                  onChange={(e) => update({ keyTerms: changed(keyTerms, i, { definition: e.target.value }) })}
                  required
                />
              </Field>
              <RemoveButton label={`Remove word ${i + 1}`} onClick={() => update({ keyTerms: without(keyTerms, i) })} />
            </div>
          ))}
          <Button variant="secondary" onClick={() => update({ keyTerms: [...keyTerms, { term: '', definition: '' }] })}>
            Add a key word
          </Button>
        </div>
      </Card>

      <Card title="Quiz">
        {loaded.quizLocked ? (
          <Alert tone="info">
            A learner has already opened this quiz, so its questions can no longer change. You can still correct the
            lesson text.
          </Alert>
        ) : (
          <div className="space-y-6">
            <p className="text-sm text-purple-300">
              Check every answer. Learners are marked on the one you select. You can change the quiz until the first
              learner opens it.
            </p>
            {questions.map((question, i) => (
              <fieldset key={i} className="space-y-3 border-t border-purple-300/20 pt-4">
                <legend className="text-sm font-semibold text-purple-100">Question {i + 1}</legend>
                <Field id={`question-${i}`} label="Question">
                  <TextInput
                    id={`question-${i}`}
                    value={question.text}
                    onChange={(e) => update({ questions: changed(questions, i, { text: e.target.value }) })}
                    required
                  />
                </Field>
                {question.options.map((option, o) => (
                  <div key={o} className="flex items-center gap-3">
                    <input
                      type="radio"
                      name={`correct-${i}`}
                      checked={question.correct === o}
                      onChange={() => update({ questions: changed(questions, i, { correct: o }) })}
                      aria-label={`Answer ${o + 1} is correct`}
                    />
                    <TextInput
                      aria-label={`Question ${i + 1}, answer ${o + 1}`}
                      value={option}
                      onChange={(e) =>
                        update({
                          questions: changed(questions, i, {
                            options: question.options.map((x, j) => (j === o ? e.target.value : x)),
                          }),
                        })
                      }
                      required
                    />
                  </div>
                ))}
                <Field id={`explanation-${i}`} label="Why this answer is right">
                  <TextInput
                    id={`explanation-${i}`}
                    value={question.explanation}
                    onChange={(e) => update({ questions: changed(questions, i, { explanation: e.target.value }) })}
                  />
                </Field>
                <RemoveButton
                  label={`Remove question ${i + 1}`}
                  onClick={() => update({ questions: without(questions, i) })}
                />
              </fieldset>
            ))}
            <Button
              variant="secondary"
              onClick={() =>
                update({
                  questions: [
                    ...questions,
                    { text: '', options: Array<string>(MAX_OPTIONS).fill(''), correct: 0, explanation: '' },
                  ],
                })
              }
            >
              Add a question
            </Button>
          </div>
        )}
      </Card>

      {save.isError && (
        <Alert tone="error">{getErrorMessage(save.error, 'Your changes were not saved. Please try again.')}</Alert>
      )}
      {save.isSuccess && (
        <Alert tone="success">Saved. Learners who have this lesson now see the corrected version.</Alert>
      )}
      <div className="flex flex-wrap gap-3">
        <Button type="submit" loading={save.isPending} data-testid="lesson-edit-save">
          Save changes
        </Button>
        <ButtonLink href={ROUTES.lesson(loaded.id)} variant="secondary">
          View lesson
        </ButtonLink>
      </div>
      <Card title="Ready for learners?">
        <LessonReview lessonId={loaded.id} reviewed={reviewed} unsaved={unsaved} onReviewed={() => setReviewed(true)} />
      </Card>
    </form>
  );
}

export default function LessonEditScreen() {
  const { id } = useParams<{ id: string }>();
  // Never refetch while the teacher is typing.
  const lesson = useQuery({
    queryKey: lessonKeys.edit(id),
    queryFn: () => lessonsApi.getEdit(id),
    staleTime: Infinity,
    gcTime: 0,
  });

  return (
    <div className="mx-auto max-w-3xl space-y-6">
      <PageHeader title="Edit lesson" description="Check what the AI wrote and correct anything that is wrong." />
      {lesson.isLoading ? (
        <LoadingState label="Loading the lesson…" />
      ) : lesson.data ? (
        <LessonForm loaded={lesson.data} />
      ) : (
        <Alert tone="error">{getErrorMessage(lesson.error, 'Could not load this lesson.')}</Alert>
      )}
    </div>
  );
}
