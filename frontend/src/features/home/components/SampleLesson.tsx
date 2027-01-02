'use client';

import { useState, useSyncExternalStore } from 'react';
import { ArrowLeft, ArrowRight, Square, Volume2 } from 'lucide-react';
import { Button } from '@/components/ui';
import { useTextToSpeech } from '@/features/accessibility';
import { cn } from '@/lib/cn';
import styles from '../home.module.css';
import { PlantPicture, type PlantPart } from './PlantPicture';

type Style = 'standard' | 'letters' | 'steps' | 'calm';

const STYLES: { value: Style; label: string; note: string }[] = [
  { value: 'standard', label: 'Standard', note: 'The lesson as the teacher checked it.' },
  { value: 'letters', label: 'Clear letters', note: 'An easy-read font, wider spacing and a Listen button.' },
  { value: 'steps', label: 'Small steps', note: 'One short part at a time, in bigger text.' },
  { value: 'calm', label: 'Calm screen', note: 'Quiet colours, plain words and nothing moving.' },
];

const PARAGRAPHS: Record<Exclude<Style, 'steps'>, string[]> = {
  standard: [
    'Plants absorb water from the soil through their roots. The stem carries that water up to the leaves.',
    'The leaves combine the water with sunlight and air to make food. Without enough water, the leaves droop and the plant stops growing.',
  ],
  letters: [
    'Roots take in water from the soil. The stem carries the water up to the leaves.',
    'Leaves use water, sunlight and air to make food. A plant without water droops and stops growing.',
  ],
  calm: [
    'A plant has roots, a stem and leaves. The roots take in water. The stem moves the water to the leaves.',
    'The leaves make food from water, sunlight and air. If there is no water, the plant stops growing.',
  ],
};

const STEPS: { part: PlantPart; text: string }[] = [
  { part: 'roots', text: 'Roots drink water from the soil.' },
  { part: 'stem', text: 'The stem carries the water up.' },
  { part: 'leaves', text: 'Leaves use water, sun and air to make food.' },
];

const noSubscription = () => () => undefined;

/** One short lesson a visitor can switch between the styles learners really get. */
export function SampleLesson() {
  const [style, setStyle] = useState<Style>('standard');
  const [step, setStep] = useState(0);
  const { speak, stop, isSpeaking } = useTextToSpeech();
  const canSpeak = useSyncExternalStore(
    noSubscription,
    () => 'speechSynthesis' in window,
    () => false,
  );

  const inSteps = style === 'steps';
  const paragraphs = inSteps ? [STEPS[step].text] : PARAGRAPHS[style];
  const change = (apply: () => void) => {
    stop();
    apply();
  };

  return (
    <div>
      <div role="group" aria-label="Show the sample lesson as" className={styles.choices}>
        {STYLES.map(({ value, label }) => (
          <button
            key={value}
            type="button"
            aria-pressed={style === value}
            onClick={() =>
              change(() => {
                setStyle(value);
                setStep(0);
              })
            }
          >
            {label}
          </button>
        ))}
      </div>

      <section
        aria-label="Sample lesson"
        data-theme={style === 'calm' ? 'calm' : undefined}
        className={cn(styles.sheet, styles[style])}
      >
        <PlantPicture focus={inSteps ? STEPS[step].part : undefined} className={styles.picture} />
        <div className={styles.lesson}>
          <h2>Why plants need water</h2>
          <div aria-live="polite" className={styles.words}>
            {paragraphs.map((text) => (
              <p key={text}>{text}</p>
            ))}
          </div>
          <div className={styles.controls}>
            {inSteps && (
              <>
                <Button
                  variant="secondary"
                  disabled={step === 0}
                  onClick={() => change(() => setStep(step - 1))}
                  icon={<ArrowLeft size={18} aria-hidden="true" />}
                >
                  Back
                </Button>
                <Button
                  disabled={step === STEPS.length - 1}
                  onClick={() => change(() => setStep(step + 1))}
                  icon={<ArrowRight size={18} aria-hidden="true" />}
                >
                  Next
                </Button>
                <span>
                  Part {step + 1} of {STEPS.length}
                </span>
              </>
            )}
            {canSpeak && (style === 'letters' || inSteps) && (
              <Button
                variant="secondary"
                onClick={() => (isSpeaking ? stop() : speak(paragraphs.join(' ')))}
                icon={isSpeaking ? <Square size={18} aria-hidden="true" /> : <Volume2 size={18} aria-hidden="true" />}
              >
                {isSpeaking ? 'Stop' : 'Listen'}
              </Button>
            )}
          </div>
        </div>
      </section>
      <p className={styles.note} aria-live="polite">
        {STYLES.find((s) => s.value === style)!.note}
      </p>
    </div>
  );
}
