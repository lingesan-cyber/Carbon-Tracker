import React, { useState, useEffect } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import LanguageSelector from '../components/common/LanguageSelector';
import {
  Leaf,
  Mail,
  Lock,
  Eye,
  EyeOff,
  ArrowLeft,
  ArrowRight,
  AlertCircle,
  ShieldCheck,
  Trees,
  User,
  Building2,
} from 'lucide-react';
import Button from '../components/common/Button';
import { useAuth } from '../context/AuthContext';
import { useNotification } from '../context/NotificationContext';
import { authService } from '../services/authService';

const LoginPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const [accountMode, setAccountMode] = useState(() =>
    new URLSearchParams(location.search).get('mode') === 'organization' ? 'organization' : 'individual'
  ); // 'individual' | 'organization'
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);

  const { login, loginOrganization } = useAuth();
  const { showNotification } = useNotification();

  const rawRedirect = new URLSearchParams(location.search).get('redirect');
  const stateFrom = location.state?.from
    ? `${location.state.from.pathname || ''}${location.state.from.search || ''}`
    : '';
  const candidateFrom = (rawRedirect || stateFrom || '').trim();
  const isSafeInternalPath =
    candidateFrom.startsWith('/') &&
    !candidateFrom.startsWith('//') &&
    !candidateFrom.startsWith('/\\') &&
    !/[\r\n\t]/.test(candidateFrom);
  const from =
    isSafeInternalPath &&
    !candidateFrom.startsWith('/admin') &&
    !candidateFrom.startsWith('/org')
      ? candidateFrom
      : '/dashboard';
  const adminFrom =
    isSafeInternalPath &&
    (candidateFrom === '/admin' || candidateFrom.startsWith('/admin/') || candidateFrom.startsWith('/admin?'))
      ? candidateFrom
      : '/admin/dashboard';

  useEffect(() => {
    const params = new URLSearchParams(location.search);
    const modeParam = params.get('mode');
    if (modeParam === 'organization') {
      setAccountMode('organization');
    } else if (modeParam === 'individual') {
      setAccountMode('individual');
    }
    const queryError = params.get('error');
    if (queryError) {
      try {
        setError(decodeURIComponent(queryError));
      } catch {
        setError(queryError);
      }
    } else if (location.state?.error) {
      setError(location.state.error);
    }
  }, [location.search, location.state]);

  const handleModeSwitch = (mode) => {
    if (mode === accountMode) return;
    setAccountMode(mode);
    setError('');
  };

  const handleGoogleLogin = () => {
    window.location.href = authService.getGoogleAuthUrl();
  };

  const getLoginErrorMessage = (err) => {
    const status = err.response?.status;
    const rawMsg = err.response?.data?.message || '';

    if (status === 403 && rawMsg.includes('currently under review')) {
      return t('org.auth.loginPending', {
        defaultValue:
          'Your organization registration is currently under review. You will be able to sign in once the administration team approves your application.',
      });
    }
    if (status === 403 && rawMsg.includes('was not approved')) {
      return t('org.auth.loginRejected', {
        defaultValue:
          'Your organization application was not approved. Please contact Carbon Tracker administration for further information.',
      });
    }
    if (status === 401 || status === 403) {
      return rawMsg || t('auth.errors.invalidCredentials');
    }
    if (!err.response && err.request) {
      return t('auth.errors.connectionFailed');
    }
    if (status >= 500) {
      return t('auth.errors.serverError');
    }
    return rawMsg || t('auth.errors.signInFailed');
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!email || !password) {
      setError(t('auth.errors.emailAndPasswordRequired'));
      return;
    }

    setError('');
    setIsSubmitting(true);

    try {
      if (accountMode === 'organization') {
        const res = await loginOrganization({ email, password });
        showNotification(
          t('notifications.welcomeBack', { name: res.user.organizationName || res.user.name }),
          'success'
        );
        navigate('/org/dashboard', { replace: true });
      } else {
        const res = await login({ email, password });
        if (res.user?.mustChangePassword) {
          showNotification(
            t('auth.forceChange.loginNotice', { defaultValue: 'Please change your temporary password to continue.' }),
            'info'
          );
          navigate('/change-password', { replace: true });
        } else {
          showNotification(
            t('notifications.welcomeBack', { name: res.user.name || t('auth.ecoChampion') }),
            'success'
          );
          navigate(res.user.role === 'ADMIN' ? adminFrom : from, { replace: true });
        }
      }
    } catch (err) {
      setError(getLoginErrorMessage(err));
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen flex bg-slate-50">
      {/* Left Column: Form */}
      <div className="flex-1 flex flex-col justify-center px-6 sm:px-12 lg:px-20 pt-20 pb-12 sm:py-12 relative">
        <div className="absolute top-6 left-6 right-6 flex items-center justify-between gap-3">
          <Link
            to="/"
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-white border border-slate-200 hover:border-emerald-300 text-xs sm:text-sm font-semibold text-slate-700 hover:text-emerald-700 hover:bg-emerald-50/70 shadow-sm transition-all duration-200 group"
          >
            <ArrowLeft className="w-4 h-4 text-emerald-600 transition-transform duration-200 group-hover:-translate-x-0.5" />
            <span>{t('auth.backToHome', { defaultValue: 'Back to Home' })}</span>
          </Link>
          <LanguageSelector />
        </div>
        <div className="max-w-md w-full mx-auto space-y-8 animate-fade-in">
          {/* Brand header */}
          <div>
            <div className="flex items-center gap-2.5 mb-3">
              <div className="w-10 h-10 rounded-xl bg-gradient-to-tr from-emerald-600 to-teal-500 flex items-center justify-center text-white shadow-glow">
                <Leaf className="w-6 h-6 transform -rotate-12" />
              </div>
              <span className="font-extrabold text-2xl tracking-tight text-slate-900">
                {t('app.name')}
              </span>
            </div>
            <h2 className="text-3xl font-extrabold text-slate-900 tracking-tight">
              {accountMode === 'organization'
                ? t('org.auth.signInTitle', { defaultValue: 'Organization Sign In' })
                : t('auth.signInTitle')}
            </h2>
            <p className="text-sm text-slate-500 mt-2">
              {accountMode === 'organization'
                ? t('org.auth.signInSubtitle', { defaultValue: 'Access your organization emissions & employee management portal' })
                : t('auth.signInSubtitle')}
            </p>
          </div>

          {/* Individual / Organization Toggle */}
          <div className="grid grid-cols-2 p-1 rounded-xl bg-slate-100 border border-slate-200/80 shadow-inner">
            <button
              type="button"
              onClick={() => handleModeSwitch('individual')}
              className={`flex items-center justify-center gap-2 py-2.5 px-3 rounded-lg text-xs sm:text-sm font-semibold transition-all duration-200 ${
                accountMode === 'individual'
                  ? 'bg-emerald-600 text-white shadow-sm'
                  : 'text-slate-600 hover:text-emerald-800 hover:bg-white/60'
              }`}
            >
              <User className="w-4 h-4" />
              <span>{t('org.auth.individual', { defaultValue: 'Individual' })}</span>
            </button>
            <button
              type="button"
              onClick={() => handleModeSwitch('organization')}
              className={`flex items-center justify-center gap-2 py-2.5 px-3 rounded-lg text-xs sm:text-sm font-semibold transition-all duration-200 ${
                accountMode === 'organization'
                  ? 'bg-emerald-600 text-white shadow-sm'
                  : 'text-slate-600 hover:text-emerald-800 hover:bg-white/60'
              }`}
            >
              <Building2 className="w-4 h-4" />
              <span>{t('org.auth.organization', { defaultValue: 'Organization' })}</span>
            </button>
          </div>

          {error && (
            <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-xs flex items-center gap-2.5">
              <AlertCircle className="w-5 h-5 flex-shrink-0" />
              <span>{error}</span>
            </div>
          )}

          {accountMode === 'individual' && (
            <>
              {/* Google Sign In Button */}
              <button
                type="button"
                onClick={handleGoogleLogin}
                className="w-full flex items-center justify-center gap-3 px-4 py-3 bg-white border border-slate-300 hover:border-slate-400 rounded-xl text-sm font-semibold text-slate-700 hover:bg-slate-50 transition-all shadow-sm active:scale-[0.99] cursor-pointer"
              >
                <svg className="w-5 h-5 flex-shrink-0" viewBox="0 0 24 24">
                  <path
                    fill="#4285F4"
                    d="M22.56 12.25c0-.78-.07-1.53-.2-2.25H12v4.26h5.92c-.26 1.37-1.04 2.53-2.21 3.31v2.77h3.57c2.08-1.92 3.28-4.74 3.28-8.09z"
                  />
                  <path
                    fill="#34A853"
                    d="M12 23c2.97 0 5.46-.98 7.28-2.66l-3.57-2.77c-.98.66-2.23 1.06-3.71 1.06-2.86 0-5.29-1.93-6.16-4.53H2.18v2.84C3.99 20.53 7.7 23 12 23z"
                  />
                  <path
                    fill="#FBBC05"
                    d="M5.84 14.09c-.22-.66-.35-1.36-.35-2.09s.13-1.43.35-2.09V7.06H2.18C1.43 8.55 1 10.22 1 12s.43 3.45 1.18 4.94l2.85-2.22.81-.63z"
                  />
                  <path
                    fill="#EA4335"
                    d="M12 5.38c1.62 0 3.06.56 4.21 1.64l3.15-3.15C17.45 2.09 14.97 1 12 1 7.7 1 3.99 3.47 2.18 7.06l3.66 2.84c.87-2.6 3.3-4.52 6.16-4.52z"
                  />
                </svg>
                <span>{t('auth.continueWithGoogle', { defaultValue: 'Continue with Google' })}</span>
              </button>

              {/* Divider */}
              <div className="relative flex items-center justify-center my-1">
                <div className="border-t border-slate-200 w-full" />
                <span className="bg-slate-50 px-3 text-xs uppercase text-slate-400 font-medium tracking-wider whitespace-nowrap">
                  {t('auth.orContinueWithEmail', { defaultValue: 'Or continue with email' })}
                </span>
                <div className="border-t border-slate-200 w-full" />
              </div>
            </>
          )}

          <form onSubmit={handleSubmit} className="space-y-5">
            <div>
              <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-2">
                {accountMode === 'organization'
                  ? t('org.auth.orgEmail', { defaultValue: 'Organization Email' })
                  : t('auth.email')}
              </label>
              <div className="relative">
                <Mail className="w-5 h-5 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type="email"
                  required
                  value={email}
                  onChange={(e) => {
                    setEmail(e.target.value);
                    setError('');
                  }}
                  placeholder={
                    accountMode === 'organization'
                      ? t('org.profile.placeholders.contactEmail')
                      : t('auth.emailPlaceholder')
                  }
                  className="w-full pl-11 pr-4 py-3 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all"
                />
              </div>
            </div>

            <div>
              <div className="flex items-center justify-between mb-2">
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-700">
                  {t('auth.password')}
                </label>
                <Link
                  to={accountMode === 'organization' ? '/forgot-password?mode=organization' : '/forgot-password'}
                  className="text-xs font-semibold text-emerald-700 hover:text-emerald-800 hover:underline transition-colors"
                >
                  {t('auth.forgotPassword', { defaultValue: 'Forgot password?' })}
                </Link>
              </div>
              <div className="relative">
                <Lock className="w-5 h-5 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                <input
                  type={showPassword ? 'text' : 'password'}
                  required
                  value={password}
                  onChange={(e) => {
                    setPassword(e.target.value);
                    setError('');
                  }}
                  placeholder={t('auth.passwordPlaceholder')}
                  className="w-full pl-11 pr-12 py-3 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all"
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((visible) => !visible)}
                  aria-label={showPassword ? t('auth.hidePassword') : t('auth.showPassword')}
                  className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                >
                  {showPassword ? <EyeOff className="w-5 h-5" /> : <Eye className="w-5 h-5" />}
                </button>
              </div>
            </div>

            <Button
              type="submit"
              variant="primary"
              size="lg"
              className="w-full"
              isLoading={isSubmitting}
            >
              <span>{t('auth.signIn')}</span>
              <ArrowRight className="w-4 h-4 ml-1" />
            </Button>
          </form>

          {/* Link to Registration */}
          <div className="text-center pt-2">
            <p className="text-sm text-slate-600">
              {t('auth.noAccount')}{' '}
              <Link
                to={accountMode === 'organization' ? '/register?mode=organization' : '/register'}
                className="font-bold text-emerald-700 hover:text-emerald-800 hover:underline"
              >
                {t('auth.registerNow')}
              </Link>
            </p>
          </div>
        </div>
      </div>

      {/* Right Column: Environmental Hero Showcase */}
      <div className="hidden lg:flex flex-1 relative bg-gradient-to-br from-forest-950 via-emerald-950 to-forest-900 text-white p-12 flex-col justify-between overflow-hidden">
        {/* Glow orb */}
        <div className="absolute top-1/4 right-1/4 w-96 h-96 bg-emerald-500/20 rounded-full blur-3xl pointer-events-none" />

        <div className="relative z-10 flex items-center justify-between">
          <div className="flex items-center gap-2 px-3 py-1.5 rounded-full bg-emerald-900/60 border border-emerald-700/50 text-emerald-300 text-xs font-semibold backdrop-blur-md">
            <ShieldCheck className="w-4 h-4 text-emerald-400" />
            <span>{t('auth.platformBadge')}</span>
          </div>
          <span className="text-xs text-emerald-300/60 font-mono">{t('auth.versionReady')}</span>
        </div>

        <div className="relative z-10 space-y-6 max-w-lg">
          <div className="inline-flex p-3 rounded-2xl bg-emerald-800/40 border border-emerald-700/50 text-emerald-300 mb-2">
            <Trees className="w-8 h-8" />
          </div>
          <h1 className="text-4xl font-extrabold tracking-tight text-white leading-tight">
            {t('landing.heroTitle')}
          </h1>
          <p className="text-emerald-200/80 text-sm leading-relaxed">
            {t('landing.heroDesc')}
          </p>

          <div className="grid grid-cols-2 gap-4 pt-4 border-t border-emerald-800/60">
            <div>
              <p className="text-2xl font-black text-white">-35%</p>
              <p className="text-xs text-emerald-300/80 mt-0.5">{t('auth.statDrop')}</p>
            </div>
            <div>
              <p className="text-2xl font-black text-white">4.2M+</p>
              <p className="text-xs text-emerald-300/80 mt-0.5">{t('auth.statPrevented')}</p>
            </div>
          </div>
        </div>

        <div className="relative z-10 text-xs text-emerald-300/60 flex items-center justify-between">
          <span>{t('auth.copyright')}</span>
          <span>{t('auth.environmentFirst')}</span>
        </div>
      </div>
    </div>
  );
};

export default LoginPage;
