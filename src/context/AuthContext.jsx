import React, { createContext, useContext, useState, useEffect, useRef, useCallback } from 'react';
import { apiRequest, authMutation } from '../api/auth';

const AuthContext = createContext(null);

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(null);
  const [loading, setLoading] = useState(true);
  const [sessionError, setSessionError] = useState('');
  const [isAuthModalOpen, setIsAuthModalOpen] = useState(false);
  const [authModalTab, setAuthModalTab] = useState('login');
  const [authModalInitialRole, setAuthModalInitialRole] = useState('nano');
  const revision = useRef(0);

  const refreshSession = useCallback(async () => {
    const current = ++revision.current;
    setLoading(true);
    setSessionError('');
    try {
      const profile = await apiRequest('/api/auth/me');
      if (revision.current === current) setUser(profile);
    } catch (error) {
      if (revision.current === current) {
        setUser(null);
        if (error.status !== 401) setSessionError(error.message);
      }
    } finally {
      if (revision.current === current) setLoading(false);
    }
  }, []);

  useEffect(() => {
    try { localStorage.removeItem('cwt_auth_user'); } catch { /* old demo cache is never trusted */ }
    refreshSession();
    return () => { revision.current++; };
  }, [refreshSession]);

  const openAuthModal = (tab = 'login', role = 'nano') => {
    setAuthModalTab(tab);
    setAuthModalInitialRole(role);
    setIsAuthModalOpen(true);
  };
  const closeAuthModal = () => setIsAuthModalOpen(false);

  const login = async (email, password) => {
    const profile = await authMutation('/api/auth/login', { email, password });
    revision.current++;
    setUser(profile);
    setLoading(false);
    setSessionError('');
    closeAuthModal();
    return profile;
  };

  const signup = async ({ name, email, password, role, company, stream }) => {
    const account = await authMutation('/api/auth/register', { name, email, password, role, company, stream });
    if (!account.emailVerified) throw new Error('Account created. Check your email to verify it before signing in.');
    try {
      return await login(email, password);
    } catch {
      throw new Error('Account created. Please switch to Sign In and try again.');
    }
  };

  const logout = async () => {
    await authMutation('/api/auth/logout');
    revision.current++;
    setUser(null);
    setSessionError('');
    setLoading(false);
  };

  return <AuthContext.Provider value={{
    user, loading, sessionError, refreshSession,
    isAuthenticated: !!user, isNano: user?.role === 'nano',
    isPro: user?.role === 'pro', isAdmin: user?.role === 'admin',
    isAuthModalOpen, authModalTab, authModalInitialRole,
    openAuthModal, closeAuthModal, login, signup, logout
  }}>{children}</AuthContext.Provider>;
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) throw new Error('useAuth must be used within an AuthProvider');
  return context;
};
