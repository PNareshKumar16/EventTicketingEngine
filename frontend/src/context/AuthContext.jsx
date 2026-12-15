import React, { createContext, useContext, useMemo, useState } from 'react';
import { authApi } from '../api/client';

const AuthContext = createContext(null);

const STORAGE_USER_KEY = 'ticketing_user';
const STORAGE_TOKEN_KEY = 'ticketing_token';

function loadStoredUser() {
  try {
    const raw = localStorage.getItem(STORAGE_USER_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }) {
  const [user, setUser] = useState(loadStoredUser);
  const [token, setToken] = useState(() => localStorage.getItem(STORAGE_TOKEN_KEY));

  const persistSession = (authResponse) => {
    const userData = {
      userId: authResponse.userId,
      name: authResponse.name,
      email: authResponse.email,
      role: authResponse.role,
    };
    localStorage.setItem(STORAGE_TOKEN_KEY, authResponse.token);
    localStorage.setItem(STORAGE_USER_KEY, JSON.stringify(userData));
    setToken(authResponse.token);
    setUser(userData);
    return userData;
  };

  const login = async (email, password) => {
    const data = await authApi.login({ email, password });
    return persistSession(data);
  };

  const register = async (name, email, password) => {
    const data = await authApi.register({ name, email, password });
    return persistSession(data);
  };

  const logout = () => {
    localStorage.removeItem(STORAGE_TOKEN_KEY);
    localStorage.removeItem(STORAGE_USER_KEY);
    setToken(null);
    setUser(null);
  };

  const value = useMemo(
    () => ({
      user,
      token,
      isAuthenticated: Boolean(token && user),
      isAdmin: user?.role === 'ROLE_ADMIN',
      login,
      register,
      logout,
    }),
    [user, token]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
