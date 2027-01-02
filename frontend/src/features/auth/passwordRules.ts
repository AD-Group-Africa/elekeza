/** The password policy, matching the backend (AuthService). */
export const PASSWORD_HINT = 'At least 8 characters, with at least one letter and one number.';

/** What is wrong with a new password, or null when it is acceptable. */
export function newPasswordProblem(password: string, confirm: string): string | null {
  if (password.length < 8) return 'Password must be at least 8 characters.';
  if (!/[a-zA-Z]/.test(password) || !/[0-9]/.test(password))
    return 'Password must contain at least one letter and one number.';
  if (password !== confirm) return 'The two passwords do not match.';
  return null;
}
