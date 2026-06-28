import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { api, clearStoredAuth, readStoredAuth, writeStoredAuth } from '../api/client.js';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [auth, setAuth] = useState(() => readStoredAuth());
  const [isCheckingSession, setCheckingSession] = useState(Boolean(readStoredAuth()?.accessToken));

  const login = useCallback(async ({ email, password }) => {
    const response = await api.login({ email, password });
    const nextAuth = {
      accessToken: response.accessToken,
      tokenType: response.tokenType,
      expiresInMinutes: response.expiresInMinutes,
      user: response.user
    };
    writeStoredAuth(nextAuth);
    setAuth(nextAuth);
    return nextAuth.user;
  }, []);

  const logout = useCallback(async () => {
    try {
      await api.logout();
    } catch {
      // Stateless JWT logout is client-side; backend failure should not trap the user.
    } finally {
      clearStoredAuth();
      setAuth(null);
    }
  }, []);

  useEffect(() => {
    let active = true;
    const stored = readStoredAuth();

    if (!stored?.accessToken) {
      setCheckingSession(false);
      return undefined;
    }

    api
      .me()
      .then((user) => {
        if (!active) return;
        const nextAuth = { ...stored, user };
        writeStoredAuth(nextAuth);
        setAuth(nextAuth);
      })
      .catch(() => {
        if (!active) return;
        clearStoredAuth();
        setAuth(null);
      })
      .finally(() => {
        if (active) setCheckingSession(false);
      });

    return () => {
      active = false;
    };
  }, []);

  const value = useMemo(
    () => ({
      user: auth?.user ?? null,
      token: auth?.accessToken ?? null,
      isAuthenticated: Boolean(auth?.accessToken),
      isCheckingSession,
      login,
      logout
    }),
    [auth, isCheckingSession, login, logout]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within AuthProvider');
  }
  return context;
}
