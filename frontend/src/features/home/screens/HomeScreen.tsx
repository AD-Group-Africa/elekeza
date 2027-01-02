'use client';

import { useEffect } from 'react';
import Image from 'next/image';
import Link from 'next/link';
import { useRouter } from 'next/navigation';
import { LoadingState } from '@/components/ui';
import { ROUTES } from '@/config/routes';
import { useAuth } from '@/features/auth';
import { useFamilyEnabled } from '@/features/billing/api';
import { roleHome } from '@/lib/roles';
import { HAS_SIGNED_IN_STORAGE_KEY } from '@/lib/storageKeys';
import { SampleLesson } from '../components/SampleLesson';
import styles from '../home.module.css';

const JOURNEY = [
  { title: 'A teacher adds a lesson', text: 'Typed text, a document or a scanned page.' },
  { title: 'Elekeza drafts it', text: 'Simpler wording, short sections and quiz questions.' },
  {
    title: 'The teacher checks it',
    text: 'They correct the draft. Nobody can assign a lesson that has not been checked.',
  },
  {
    title: 'Each learner reads it their way',
    text: 'In the style that suits them, with the checked lesson one tap away.',
  },
  { title: 'Home and school see how it went', text: 'Quiz results and progress reach the teacher and the parent.' },
];

const PEOPLE = [
  {
    name: 'Learners',
    className: styles.learners,
    points: [
      'Change the font, spacing, colours and text size',
      'Listen to a lesson, or take it one part at a time',
      'Answer quizzes without a countdown',
    ],
  },
  {
    name: 'Teachers',
    className: styles.teachers,
    points: [
      'Prepare one lesson for a mixed class',
      'See who may need more support, and on which lesson',
      'Take attendance, set assignments and mark them',
    ],
  },
  {
    name: 'Parents',
    className: styles.parents,
    points: [
      'Follow lessons, results and attendance',
      'Message the teacher',
      'Decide how your child’s information is used',
    ],
  },
  {
    name: 'Schools',
    className: styles.schools,
    points: [
      'Bring in learners from a spreadsheet',
      'Manage staff, classes, timetables and fees',
      'Control which guardian is linked to which child',
    ],
  },
];

const PROMISES = [
  {
    title: 'It never labels a child',
    text: 'Elekeza does not diagnose. It changes how a lesson is presented, and the learner’s screen never names a condition.',
  },
  {
    title: 'Learners stay in charge of their screen',
    text: 'If a font or a colour does not help, they can change it themselves. Points and badges can be turned off.',
  },
  {
    title: 'It copes with a weak connection',
    text: 'A lesson and quiz that were opened once still work offline. Answers are sent when the internet returns.',
  },
];

/** The front page for visitors. People who are signed in go straight to their own home. */
export default function HomeScreen() {
  const router = useRouter();
  const { user, loading } = useAuth();
  const familyEnabled = useFamilyEnabled();

  useEffect(() => {
    if (loading) return;
    // Next time, a person who uses Elekeza on this device waits without seeing this page flash by.
    try {
      if (user) localStorage.setItem(HAS_SIGNED_IN_STORAGE_KEY, '1');
      else localStorage.removeItem(HAS_SIGNED_IN_STORAGE_KEY);
    } catch {
      // storage can be unavailable (private mode)
    }
    if (user) router.replace(roleHome(user.role));
    else document.documentElement.removeAttribute('data-returning');
  }, [loading, user, router]);

  if (user) {
    return (
      <main className={styles.opening}>
        <LoadingState label="Opening Elekeza…" />
      </main>
    );
  }

  return (
    <>
      <div className={styles.returning}>
        <LoadingState label="Opening Elekeza…" />
      </div>
      <div className={styles.page}>
        <a href="#main-content" className={styles.skip}>
          Skip to main content
        </a>
        <header className={styles.header}>
          <Image src="/elekeza-logo-wide.png" alt="Elekeza" width={600} height={206} priority className={styles.logo} />
          <nav aria-label="Main">
            <a href="#how" className={styles.wide}>
              How it works
            </a>
            <a href="#people" className={styles.wide}>
              Who it is for
            </a>
            <Link href={ROUTES.login} className={styles.signIn}>
              Sign in
            </Link>
          </nav>
        </header>

        <main id="main-content">
          <div className={styles.hero}>
            {/* The road from the logo, leading to the lesson. */}
            <svg viewBox="0 0 1200 700" preserveAspectRatio="none" aria-hidden="true" className={styles.road}>
              <path d="M-40 700 C240 640 420 560 560 420 C700 280 900 210 1240 190 L1240 420 C980 410 840 470 740 560 C690 610 660 660 640 700Z" />
            </svg>
            <div className={styles.heroInner}>
              <div className={styles.pitch}>
                <h1>One lesson, set out the way each child learns</h1>
                <p>
                  Elekeza helps teachers in Kenya turn a lesson into clearer text, smaller steps or a calmer screen, for
                  classes where children learn differently.
                </p>
                <div className={styles.actions}>
                  <Link href={ROUTES.schoolOnboarding} className={styles.primary}>
                    Register your school
                  </Link>
                  <Link href={ROUTES.register} className={styles.secondary}>
                    {familyEnabled ? 'Join as a parent or learner' : 'Create a learner account'}
                  </Link>
                </div>
                <p className={styles.hint}>Try the sample lesson. The buttons change how it is set out.</p>
              </div>
              <SampleLesson />
            </div>
          </div>

          <section id="how" aria-labelledby="how-title" className={styles.band}>
            <h2 id="how-title">From the teacher’s desk to the learner’s screen</h2>
            <ol className={styles.journey}>
              {JOURNEY.map(({ title, text }) => (
                <li key={title}>
                  <h3>{title}</h3>
                  <p>{text}</p>
                </li>
              ))}
            </ol>
          </section>

          <section id="people" aria-labelledby="people-title" className={styles.peopleBand}>
            <h2 id="people-title">Everyone around the child, in one place</h2>
            <div className={styles.people}>
              {PEOPLE.map(({ name, className, points }) => (
                <div key={name} className={className}>
                  <h3>{name}</h3>
                  <ul>
                    {points.map((point) => (
                      <li key={point}>{point}</li>
                    ))}
                  </ul>
                </div>
              ))}
            </div>
            {familyEnabled && (
              <p className={styles.family}>
                No school on Elekeza? <Link href={ROUTES.register}>Create a parent account</Link>, add your child and
                choose how their lessons look. They pick from lessons our own team has checked.
              </p>
            )}
          </section>

          <section aria-labelledby="promises-title" className={styles.band}>
            <h2 id="promises-title">What you can count on</h2>
            <div className={styles.promises}>
              {PROMISES.map(({ title, text }) => (
                <div key={title}>
                  <h3>{title}</h3>
                  <p>{text}</p>
                </div>
              ))}
            </div>
          </section>

          <section aria-labelledby="start-title" className={styles.start}>
            <h2 id="start-title">Start with one class and one lesson</h2>
            <div className={styles.actions}>
              <Link href={ROUTES.schoolOnboarding} className={styles.primary}>
                Register your school
              </Link>
              <Link href="/waitlist" className={styles.secondary}>
                Join the waitlist
              </Link>
            </div>
          </section>
        </main>

        <footer className={styles.footer}>
          <p>© {new Date().getFullYear()} Elekeza</p>
          <nav aria-label="Footer">
            <Link href={ROUTES.login}>Sign in</Link>
            <Link href={ROUTES.register}>Create an account</Link>
            <Link href={ROUTES.schoolOnboarding}>Register a school</Link>
          </nav>
        </footer>
      </div>
    </>
  );
}
