import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../../context/AuthContext';
import { Loader2 } from 'lucide-react';

const ProtectedRoute = ({ children }) => {
  const { t } = useTranslation();
  const { isAuthenticated, user, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50">
        <div className="flex flex-col items-center gap-3">
          <Loader2 className="w-8 h-8 text-emerald-600 animate-spin" />
          <p className="text-sm font-medium text-slate-600">{t('common.loadingApp')}</p>
        </div>
      </div>
    );
  }

  const searchParams = new URLSearchParams(location.search);
  const isUserSupportEmailLink =
    location.pathname === '/support' &&
    (searchParams.has('ticket') || searchParams.get('mode') === 'individual');
  const intendedTarget = `${location.pathname}${location.search || ''}`;

  if (!isAuthenticated) {
    const loginParams = new URLSearchParams();
    loginParams.set('mode', 'individual');
    if (intendedTarget && intendedTarget !== '/login') {
      loginParams.set('redirect', intendedTarget);
    }
    return <Navigate to={`/login?${loginParams.toString()}`} state={{ from: location }} replace />;
  }
  if (user?.role === 'ADMIN') {
    if (isUserSupportEmailLink) {
      return (
        <Navigate
          to={`/login?mode=individual&redirect=${encodeURIComponent(intendedTarget)}`}
          state={{ from: location }}
          replace
        />
      );
    }
    return <Navigate to="/admin/dashboard" replace />;
  }
  if (user?.role === 'ORGANIZATION') {
    if (isUserSupportEmailLink) {
      return (
        <Navigate
          to={`/login?mode=individual&redirect=${encodeURIComponent(intendedTarget)}`}
          state={{ from: location }}
          replace
        />
      );
    }
    return <Navigate to="/org/dashboard" replace />;
  }
  if (user?.mustChangePassword) {
    return <Navigate to="/change-password" replace />;
  }

  return children;
};

export default ProtectedRoute;
