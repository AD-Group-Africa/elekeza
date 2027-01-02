import { expect, it } from 'vitest';
import { startingVersion } from './api';

it('opens a lesson in the version written for the learner, unless they chose another', () => {
  expect(startingVersion({}, false, true)).toBe('clearer');
  expect(startingVersion({}, true, true)).toBe('step_by_step');
  expect(startingVersion({ explanationStyle: { value: 'DETAILED', source: 'EXPLICIT' } }, false, true)).toBe(
    'detailed',
  );
});

it('opens the lesson as written for everyone else', () => {
  expect(startingVersion({}, false, false)).toBeNull();
  expect(startingVersion({ explanationStyle: { value: 'DETAILED', source: 'SYSTEM' } }, false)).toBeNull();
});
