import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { Ward } from '@/features/guardian/api';
import { GuardianConsentPrompt } from './GuardianConsentPrompt';

const { active } = vi.hoisted(() => ({ active: vi.fn() }));
vi.mock('../api', () => ({ privacyApi: { active }, privacyKeys: { active: ['privacy', 'active'] } }));

const wards: Ward[] = [
  { id: 1, name: 'Amina Demo' },
  { id: 2, name: 'Brian Demo' },
];
const consent = (subjectUserId: number) => ({ type: 'LEARNER_DATA_PROCESSING', subjectUserId, withdrawnAt: null });

function show() {
  render(
    <QueryClientProvider client={new QueryClient()}>
      <GuardianConsentPrompt wards={wards} />
    </QueryClientProvider>,
  );
}

beforeEach(() => vi.clearAllMocks());

describe('GuardianConsentPrompt', () => {
  it('names only the children without consent', async () => {
    active.mockResolvedValue([consent(1)]);
    show();
    const prompt = await screen.findByTestId('consent-prompt');
    expect(prompt).toHaveTextContent('Brian Demo');
    expect(prompt).not.toHaveTextContent('Amina Demo');
  });

  it('shows nothing once every child is covered', async () => {
    active.mockResolvedValue([consent(1), consent(2)]);
    show();
    await waitFor(() => expect(active).toHaveBeenCalled());
    expect(screen.queryByTestId('consent-prompt')).toBeNull();
  });
});
