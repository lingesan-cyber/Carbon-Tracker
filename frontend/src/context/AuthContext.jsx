import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { authService } from '../services/authService';
import i18n from '../i18n/i18n';

const AuthContext = createContext(null);

export const AuthProvider = ({ children }) => {
  const [user, setUser] = useState(null);
  const [token, setToken] = useState(null);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    const storedToken = authService.getToken();
    const storedUser = authService.getCurrentUser();

    const handleUnauthorized = () => {
      setUser(null);
      setToken(null);
    };

    window.addEventListener('auth:unauthorized', handleUnauthorized);
    const restoreSession = async () => {
      if (!storedToken || !storedUser) {
        if (storedToken || storedUser) {
          authService.logout();
        }
        setLoading(false);
        return;
      }

      try {
        const authenticatedUser = await authService.getAuthenticatedUser();
        localStorage.setItem('carbon_tracker_user', JSON.stringify(authenticatedUser));
        setToken(storedToken);
        setUser(authenticatedUser);
      } catch (error) {
        if (error.response?.status === 401 || error.response?.status === 403) {
          authService.logout();
          setToken(null);
          setUser(null);
        } else {
          setToken(storedToken);
          setUser(storedUser);
        }
      } finally {
        setLoading(false);
      }
    };

    restoreSession();
    return () => window.removeEventListener('auth:unauthorized', handleUnauthorized);
  }, []);

  const login = async (credentials) => {
    const result = await authService.login(credentials);
    setToken(result.token);
    setUser(result.user);
    const savedLang = localStorage.getItem('carbon_tracker_language') || result.user?.preferredLanguage || 'en';
    if (i18n.language !== savedLang) {
      i18n.changeLanguage(savedLang);
    }
    return result;
  };

  const register = async (userData) => {
    return authService.register(userData);
  };

  const loginOrganization = async (credentials) => {
    const result = await authService.loginOrganization(credentials);
    setToken(result.token);
    setUser(result.user);
    const savedLang = localStorage.getItem('carbon_tracker_language') || 'en';
    if (i18n.language !== savedLang) {
      i18n.changeLanguage(savedLang);
    }
    return result;
  };

  const registerOrganization = async (orgData) => {
    return authService.registerOrganization(orgData);
  };

  const loginWithOAuth = (sessionData) => {
    const result = authService.saveOAuthSession(sessionData);
    setToken(result.token);
    setUser(result.user);
    const savedLang = localStorage.getItem('carbon_tracker_language') || result.user?.preferredLanguage || 'en';
    if (i18n.language !== savedLang) {
      i18n.changeLanguage(savedLang);
    }
    return result;
  };

  const exchangeOAuthCode = async (code) => {
    const result = await authService.exchangeOAuthCode(code);
    setToken(result.token);
    setUser(result.user);
    const savedLang = localStorage.getItem('carbon_tracker_language') || result.user?.preferredLanguage || 'en';
    if (i18n.language !== savedLang) {
      i18n.changeLanguage(savedLang);
    }
    return result;
  };

  const logout = useCallback(() => {
    authService.logout();
    setToken(null);
    setUser(null);
  }, []);

  const updateUser = useCallback((updatedData) => {
    if (!updatedData || typeof updatedData !== 'object') return;
    setUser((prev) => {
      if (!prev) {
        localStorage.setItem('carbon_tracker_user', JSON.stringify(updatedData));
        return updatedData;
      }
      const changed = Object.keys(updatedData).some((key) => prev[key] !== updatedData[key]);
      if (!changed) {
        return prev;
      }
      const next = { ...prev, ...updatedData };
      localStorage.setItem('carbon_tracker_user', JSON.stringify(next));
      return next;
    });
  }, []);

  const value = useMemo(
    () => ({
      user,
      token,
      isAuthenticated: !!token,
      loading,
      login,
      loginOrganization,
      loginWithOAuth,
      exchangeOAuthCode,
      register,
      registerOrganization,
      logout,
      updateUser,
    }),
    [user, token, loading, logout, updateUser]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};
