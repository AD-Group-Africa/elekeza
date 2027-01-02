'use client';

import { createContext, useContext, useState, useEffect, useCallback, useMemo } from 'react';
import { useRouter } from 'next/navigation';
import { useQueryClient } from '@tanstack/react-query';
import { ROUTES, isPublicPath } from '@/config/routes';
import { getErrorStatus } from '@/lib/api';
import { refreshSessionOnce } from '@/lib/api/sessionRefresh';
import { clearDeviceData } from '@/lib/deviceData';
import { roleHome } from '@/lib/roles';
import { authApi } from './api';
import type { RegisterInput, User } from './types';

interface AuthContextType {
  user: User | null;
  loading: boolean;
  /** Signs in. Navigates to the role's home unless `redirect` is false. */
  login: (email: string, password: string, options?: { redirect?: boolean; code?: string }) => Promise<User>;
  /** Creates a learner account and signs in, without navigating. */
  register: (input: RegisterInput) => Promise<User>;
  /** Replaces the password. Other sessions end; this one stays signed in. */
  changePassword: (currentPassword: string, newPassword: string) => Promise<User>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | null>(null);

/**
 * Who is signed in. The short access cookie ends after 15 minutes, so opening
 * the app or reloading a lesson later than that renews the session first
 * instead of sending the learner back to the sign-in page.
 */
async function currentUser(): Promise<User> {
  try {
    return await authApi.me();
  } catch (error) {
    if (getErrorStatus(error) !== 401 || isPublicPath(window.location.pathname)) throw error;
    await refreshSessionOnce();
    return authApi.me();
  }
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);
  const router = useRouter();
  const queryClient = useQueryClient();

  useEffect(() => {
    void authApi
      .csrf()
      .catch(() => undefined)
      .finally(() => {
        currentUser()
          .then(setUser)
          .catch(() => undefined)
          .finally(() => setLoading(false));
      });
  }, []);

  const login = useCallback(
    async (email: string, password: string, options?: { redirect?: boolean; code?: string }) => {
      const signedIn = await authApi.login(email, password, options?.code);
      // never show a previous user's data
      queryClient.clear();
      await clearDeviceData();
      setUser(signedIn);
      if (signedIn.mustChangePassword) router.push(ROUTES.changePassword);
      else if (options?.redirect !== false) router.push(roleHome(signedIn.role));
      return signedIn;
    },
    [router, queryClient],
  );

  const register = useCallback(
    async (input: RegisterInput) => {
      // Public sign-up creates learners and, with the Family plan, parents.
      // Staff accounts are created by the school.
      await authApi.register(input);
      return login(input.email, input.password, { redirect: false });
    },
    [login],
  );

  const changePassword = useCallback(async (currentPassword: string, newPassword: string) => {
    const updated = await authApi.changePassword(currentPassword, newPassword);
    setUser(updated);
    return updated;
  }, []);

  const logout = useCallback(async () => {
    try {
      await authApi.logout();
    } catch {
      /* signing out locally anyway */
    }
    queryClient.clear();
    await clearDeviceData();
    setUser(null);
    router.push('/login');
  }, [router, queryClient]);

  const value = useMemo(
    () => ({ user, login, register, changePassword, logout, loading }),
    [user, login, register, changePassword, logout, loading],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextType {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used within AuthProvider');
  return context;
}
