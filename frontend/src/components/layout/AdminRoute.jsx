import React from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../../context/AuthContext';
import { Loader2 } from 'lucide-react';

const AdminRoute = ({ children }) => {
  const { t } = useTranslation();
  const { isAuthenticated, user, loading } = useAuth();
  const location = useLocation();

  if (loading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50">
        <Loader2 className="w-8 h-8 text-emerald-600 animate-spin" />
      </div>
    );
  }
  const intendedTarget = `${location.pathname}${location.search || ''}`;

  if (!isAuthenticated) {
    const loginParams = new URLSearchParams();
    loginParams.set('mode', 'individual');
    if (intendedTarget && intendedTarget.startsWith('/admin')) {
      loginParams.set('redirect', intendedTarget);
    }
    return <Navigate to={`/login?${loginParams.toString()}`} state={{ from: location }} replace />;
  }
  if (user?.mustChangePassword) return <Navigate to="/change-password" replace />;
  if (user?.role !== 'ADMIN') {
    const loginParams = new URLSearchParams();
    loginParams.set('mode', 'individual');
    if (intendedTarget && intendedTarget.startsWith('/admin')) {
      loginParams.set('redirect', intendedTarget);
    }
    return (
      <Navigate
        to={`/login?${loginParams.toString()}`}
        state={{
          from: location,
          error: t('auth.adminSignInRequired'),
        }}
        replace
      />
    );
  }
  return children;
};

export default AdminRoute;
