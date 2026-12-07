import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import {
  apiRequest,
  loadStoredSession,
  registerSessionListener,
  saveStoredSession,
} from '../lib/api';
import type { AuthResponse, RegisterResponse, UserSummary } from '../lib/types';

interface AuthContextValue {
  session: AuthResponse | null;
  user: UserSummary | null;
  isAuthenticated: boolean;
  hasRole: (role: string) => boolean;
  hasPermission: (permission: string) => boolean;
  login: (email: string, password: string) => Promise<AuthResponse>;
  loginWithGoogleMock: (email: string, fullName: string) => Promise<AuthResponse>;
  register: (payload: {
    email: string;
    password: string;
    fullName: string;
    phone?: string;
  }) => Promise<RegisterResponse>;
  verifyEmail: (token: string) => Promise<void>;
  refreshProfile: () => Promise<UserSummary | null>;
  logout: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState<AuthResponse | null>(() => loadStoredSession());

  useEffect(() => {
    registerSessionListener(setSession);
  }, []);

  const persist = useCallback((next: AuthResponse | null) => {
    saveStoredSession(next);
    setSession(next);
  }, []);

  const login = useCallback(
    async (email: string, password: string) => {
      const data = await apiRequest<AuthResponse>('/api/public/auth/login', {
        method: 'POST',
        auth: false,
        body: { email, password },
      });
      persist(data);
      return data;
    },
    [persist],
  );

  const loginWithGoogleMock = useCallback(
    async (email: string, fullName: string) => {
      const data = await apiRequest<AuthResponse>('/api/public/auth/google', {
        method: 'POST',
        auth: false,
        body: {
          email,
          fullName,
          googleSub: `google-web-${email.trim().toLowerCase()}`,
        },
      });
      persist(data);
      return data;
    },
    [persist],
  );

  const register = useCallback(
    async (payload: { email: string; password: string; fullName: string; phone?: string }) => {
      return apiRequest<RegisterResponse>('/api/public/auth/register', {
        method: 'POST',
        auth: false,
        body: payload,
      });
    },
    [],
  );

  const verifyEmail = useCallback(async (token: string) => {
    await apiRequest('/api/public/auth/verify-email', {
      method: 'POST',
      auth: false,
      body: { token },
    });
  }, []);

  const refreshProfile = useCallback(async () => {
    const current = loadStoredSession();
    if (!current) {
      return null;
    }
    const profile = await apiRequest<UserSummary>('/api/users/me');
    persist({ ...current, user: profile });
    return profile;
  }, [persist]);

  const logout = useCallback(async () => {
    const current = loadStoredSession();
    try {
      if (current?.accessToken) {
        await apiRequest('/api/auth/logout', {
          method: 'POST',
          body: { refreshToken: current.refreshToken },
        });
      }
    } catch {
      // Clear local session regardless
    } finally {
      persist(null);
    }
  }, [persist]);

  const user = session?.user ?? null;

  const hasRole = useCallback(
    (role: string) => Boolean(user?.roles?.includes(role)),
    [user],
  );

  const hasPermission = useCallback(
    (perm: string) => Boolean(user?.permissions?.includes(perm)),
    [user],
  );

  const value = useMemo<AuthContextValue>(
    () => ({
      session,
      user,
      isAuthenticated: Boolean(session?.accessToken && user),
      hasRole,
      hasPermission,
      login,
      loginWithGoogleMock,
      register,
      verifyEmail,
      refreshProfile,
      logout,
    }),
    [
      session,
      user,
      hasRole,
      hasPermission,
      login,
      loginWithGoogleMock,
      register,
      verifyEmail,
      refreshProfile,
      logout,
    ],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within AuthProvider');
  }
  return ctx;
}
