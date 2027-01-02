import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import ChangePasswordScreen from './ChangePasswordScreen';

const { replace, auth } = vi.hoisted(() => ({
  replace: vi.fn(),
  auth: {
    user: null as { role: string; mustChangePassword?: boolean } | null,
    loading: false,
    changePassword: vi.fn(),
    logout: vi.fn(),
  },
}));

vi.mock('next/navigation', () => ({
  useRouter: () => ({ push: vi.fn(), replace, back: vi.fn() }),
}));
vi.mock('../AuthProvider', () => ({ useAuth: () => auth }));

function fill(current: string, next: string, confirm: string) {
  fireEvent.change(document.getElementById('current-password')!, { target: { value: current } });
  fireEvent.change(document.getElementById('new-password')!, { target: { value: next } });
  fireEvent.change(document.getElementById('confirm-password')!, { target: { value: confirm } });
  fireEvent.submit(screen.getByTestId('change-password-form'));
}

beforeEach(() => {
  vi.clearAllMocks();
  auth.user = { role: 'STUDENT', mustChangePassword: true };
  auth.changePassword.mockResolvedValue({ role: 'STUDENT', mustChangePassword: false });
});

describe('ChangePasswordScreen', () => {
  it('explains why a temporary password must be replaced, and offers sign out', () => {
    render(<ChangePasswordScreen />);
    expect(screen.getByText('Choose Your Own Password')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Sign out' })).toBeInTheDocument();
  });

  it('does not call the server when the passwords differ or are too weak', () => {
    render(<ChangePasswordScreen />);
    fill('temp', 'mypassword1', 'mypassword2');
    expect(screen.getByText('The two passwords do not match.')).toBeInTheDocument();
    fill('temp', 'onlyletters', 'onlyletters');
    expect(screen.getByText('Password must contain at least one letter and one number.')).toBeInTheDocument();
    expect(auth.changePassword).not.toHaveBeenCalled();
  });

  it('saves the new password and opens the home page', async () => {
    render(<ChangePasswordScreen />);
    fill('kt7m-w3hb-9pxe', 'mypassword1', 'mypassword1');
    await waitFor(() => expect(replace).toHaveBeenCalledWith('/student-home'));
    expect(auth.changePassword).toHaveBeenCalledWith('kt7m-w3hb-9pxe', 'mypassword1');
  });

  it('sends signed-out visitors to sign in', async () => {
    auth.user = null;
    render(<ChangePasswordScreen />);
    await waitFor(() => expect(replace).toHaveBeenCalledWith('/login'));
  });
});
