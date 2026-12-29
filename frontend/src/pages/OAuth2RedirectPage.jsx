import React, { useEffect, useRef } from 'react';
import { useNavigate, useLocation } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { useAuth } from '../context/AuthContext';
import { useNotification } from '../context/NotificationContext';
import { Leaf, Loader2 } from 'lucide-react';

const OAuth2RedirectPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const { exchangeOAuthCode } = useAuth();
  const { showNotification } = useNotification();
  const processedRef = useRef(false);

  useEffect(() => {
    if (processedRef.current) return;
    processedRef.current = true;

    const params = new URLSearchParams(location.search);
    const code = params.get('code');
    const error = params.get('error');

    if (error) {
      let decodedError = error;
      try {
        decodedError = decodeURIComponent(error);
      } catch {
        // Keep already-decoded or malformed string safely
      }
      showNotification(decodedError || t('auth.oauth.failed'), 'error');
      navigate('/login', { replace: true, state: { error: decodedError } });
      return;
    }

    if (code) {
      exchangeOAuthCode(code)
        .then((session) => {
          showNotification(
            t('notifications.welcomeBack', { name: session.user.name || t('auth.ecoChampion') }),
            'success'
          );
          if (session.user.mustChangePassword) {
            navigate('/change-password', { replace: true });
            return;
          }
          const dest =
            session.user.role === 'ADMIN'
              ? '/admin/dashboard'
              : session.user.role === 'ORGANIZATION'
              ? '/org/dashboard'
              : '/dashboard';
          navigate(dest, { replace: true });
        })
        .catch((err) => {
          const message =
            err.response?.data?.message || t('auth.oauth.expiredCode');
          showNotification(message, 'error');
          navigate('/login', { replace: true, state: { error: message } });
        });
    } else {
      navigate('/login', { replace: true });
    }
  }, [location.search, exchangeOAuthCode, navigate, showNotification, t]);

  return (
    <div className="min-h-screen flex items-center justify-center bg-slate-50 px-4">
      <div className="max-w-md w-full text-center space-y-6 p-8 bg-white rounded-2xl shadow-sm border border-slate-200">
        <div className="w-16 h-16 mx-auto rounded-2xl bg-gradient-to-tr from-emerald-600 to-teal-500 flex items-center justify-center text-white shadow-glow">
          <Leaf className="w-8 h-8 transform -rotate-12 animate-pulse" />
        </div>
        <div className="space-y-2">
          <h2 className="text-xl font-bold text-slate-800">{t('auth.oauth.title')}</h2>
          <p className="text-sm text-slate-500">{t('auth.oauth.subtitle')}</p>
        </div>
        <div className="flex items-center justify-center gap-2 text-emerald-600 font-medium text-sm">
          <Loader2 className="w-5 h-5 animate-spin" />
          <span>{t('auth.oauth.finalizing')}</span>
        </div>
      </div>
    </div>
  );
};

export default OAuth2RedirectPage;
