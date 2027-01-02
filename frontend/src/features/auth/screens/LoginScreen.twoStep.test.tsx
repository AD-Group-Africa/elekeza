import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { AxiosError, type AxiosResponse } from 'axios';
import { expect, it, vi } from 'vitest';
import LoginScreen from './LoginScreen';

const { login } = vi.hoisted(() => ({ login: vi.fn() }));

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(),
  useRouter: () => ({ push: vi.fn(), replace: vi.fn() }),
  usePathname: () => '/login',
}));
vi.mock('../AuthProvider', () => ({ useAuth: () => ({ user: null, loading: false, login }) }));

it('asks for a two-step code only when the server wants one, then sends it', async () => {
  const response = { status: 403, data: { error: 'Enter the code', code: 'MFA_REQUIRED' } } as AxiosResponse;
  login.mockRejectedValueOnce(new AxiosError('Forbidden', undefined, undefined, undefined, response));
  login.mockResolvedValueOnce({});
  render(<LoginScreen />);
  expect(screen.queryByLabelText(/Two-step code/)).not.toBeInTheDocument();

  fireEvent.change(screen.getByPlaceholderText('Enter your email'), { target: { value: 'a@b.co' } });
  fireEvent.change(screen.getByPlaceholderText('Enter your password'), { target: { value: 'secret' } });
  fireEvent.click(screen.getByRole('button', { name: 'Login' }));

  fireEvent.change(await screen.findByLabelText(/Two-step code/), { target: { value: '123456' } });
  fireEvent.click(screen.getByRole('button', { name: 'Login' }));
  await waitFor(() => expect(login).toHaveBeenLastCalledWith('a@b.co', 'secret', { code: '123456' }));
});
