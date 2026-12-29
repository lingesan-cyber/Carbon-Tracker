import React, { useState, useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import LanguageSelector from '../components/common/LanguageSelector';
import {
  Leaf,
  Mail,
  Lock,
  Eye,
  EyeOff,
  ArrowRight,
  ArrowLeft,
  AlertCircle,
  CheckCircle2,
  ShieldCheck,
  Trees,
  KeyRound,
  RotateCcw,
} from 'lucide-react';
import Button from '../components/common/Button';
import { authService } from '../services/authService';
import { useNotification } from '../context/NotificationContext';

const ForgotPasswordPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const { showNotification } = useNotification();
  const isOrganization = new URLSearchParams(location.search).get('mode') === 'organization';

  // Current step: 1 = Email, 2 = OTP, 3 = New Password, 4 = Success
  const [step, setStep] = useState(1);

  // Form states
  const [email, setEmail] = useState('');
  const [otp, setOtp] = useState(['', '', '', '', '', '']);
  const [resetToken, setResetToken] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);

  // Status & loading
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [cooldown, setCooldown] = useState(0);

  // OTP inputs refs
  const inputRefs = useRef([]);

  // Cooldown countdown timer
  useEffect(() => {
    if (cooldown <= 0) return;
    const timer = setInterval(() => {
      setCooldown((prev) => (prev > 0 ? prev - 1 : 0));
    }, 1000);
    return () => clearInterval(timer);
  }, [cooldown]);

  // Focus first OTP input when moving to Step 2
  useEffect(() => {
    if (step === 2 && inputRefs.current[0]) {
      inputRefs.current[0].focus();
    }
  }, [step]);

  // Auto redirect on Step 4
  useEffect(() => {
    if (step === 4) {
      const redirectTimer = setTimeout(() => {
        navigate(isOrganization ? '/login?mode=organization' : '/login', { replace: true });
      }, 4000);
      return () => clearTimeout(redirectTimer);
    }
  }, [step, navigate, isOrganization]);

  // Step 1: Request OTP
  const handleRequestOtp = async (e) => {
    if (e) e.preventDefault();
    if (!email || !email.includes('@')) {
      setError(t('auth.forgot.invalidEmail'));
      return;
    }

    setError('');
    setIsSubmitting(true);

    try {
      const res = isOrganization
        ? await authService.forgotPasswordOrganization(email.trim())
        : await authService.forgotPassword(email.trim());
      setCooldown(res.cooldownSeconds || 60);
      showNotification(res.message || t('auth.forgot.codeSentToast'), 'info');
      setStep(2);
    } catch (err) {
      const msg = err.response?.data?.message || t('auth.forgot.sendFailed');
      setError(msg);
    } finally {
      setIsSubmitting(false);
    }
  };

  // Step 2: Handle OTP input
  const handleOtpChange = (index, value) => {
    if (!/^\d*$/.test(value)) return;

    const newOtp = [...otp];
    newOtp[index] = value.slice(-1);
    setOtp(newOtp);
    setError('');

    // Advance to next box if digit entered
    if (value && index < 5 && inputRefs.current[index + 1]) {
      inputRefs.current[index + 1].focus();
    }
  };

  const handleOtpKeyDown = (index, e) => {
    if (e.key === 'Backspace' && !otp[index] && index > 0 && inputRefs.current[index - 1]) {
      inputRefs.current[index - 1].focus();
    }
  };

  const handleOtpPaste = (e) => {
    e.preventDefault();
    const pasted = e.clipboardData.getData('text').trim();
    if (/^\d{6}$/.test(pasted)) {
      const digits = pasted.split('');
      setOtp(digits);
      if (inputRefs.current[5]) {
        inputRefs.current[5].focus();
      }
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    const fullOtp = otp.join('');
    if (fullOtp.length !== 6) {
      setError(t('auth.forgot.incompleteOtp'));
      return;
    }

    setError('');
    setIsSubmitting(true);

    try {
      const res = isOrganization
        ? await authService.verifyOtpOrganization(email.trim(), fullOtp)
        : await authService.verifyOtp(email.trim(), fullOtp);
      setResetToken(res.resetToken);
      showNotification(t('auth.forgot.codeConfirmedToast'), 'success');
      setStep(3);
    } catch (err) {
      const msg = err.response?.data?.message || t('auth.forgot.invalidOtp');
      setError(msg);
    } finally {
      setIsSubmitting(false);
    }
  };

  // Step 3: Handle Reset Password
  const handleResetPassword = async (e) => {
    e.preventDefault();

    if (!newPassword || newPassword.length < 6) {
      setError(t('auth.forgot.passwordMinLength'));
      return;
    }
    if (newPassword !== confirmPassword) {
      setError(t('auth.errors.passwordMismatch'));
      return;
    }

    setError('');
    setIsSubmitting(true);

    try {
      const resetPayload = {
        email: email.trim(),
        resetToken,
        newPassword,
        confirmPassword,
      };
      if (isOrganization) {
        await authService.resetPasswordOrganization(resetPayload);
      } else {
        await authService.resetPassword(resetPayload);
      }
      showNotification(t('auth.forgot.resetSuccessToast'), 'success');
      setStep(4);
    } catch (err) {
      const msg = err.response?.data?.message || t('auth.forgot.resetFailed');
      setError(msg);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="min-h-screen flex bg-slate-50">
      {/* Left Column: Flow Content */}
      <div className="flex-1 flex flex-col justify-center px-6 sm:px-12 lg:px-20 py-12 relative">
        <div className="absolute top-6 right-6">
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

            {/* Step progress pills */}
            <div className="flex items-center gap-1.5 mb-4">
              {[1, 2, 3].map((s) => (
                <div
                  key={s}
                  className={`h-1.5 flex-1 rounded-full transition-all duration-300 ${
                    step >= s ? 'bg-emerald-600' : 'bg-slate-200'
                  }`}
                />
              ))}
            </div>

            <h2 className="text-3xl font-extrabold text-slate-900 tracking-tight">
              {step === 1 && t('auth.forgotPasswordTitle')}
              {step === 2 && t('auth.verifyCodeTitle')}
              {step === 3 && t('auth.resetPasswordTitle')}
              {step === 4 && t('auth.resetSuccessTitle')}
            </h2>
            <p className="text-sm text-slate-500 mt-2">
              {step === 1 && t('auth.forgot.step1Subtitle')}
              {step === 2 && t('auth.forgot.step2Subtitle', { email })}
              {step === 3 && t('auth.forgot.step3Subtitle')}
              {step === 4 && t('auth.forgot.step4Subtitle')}
            </p>
          </div>

          {/* Error Banner */}
          {error && (
            <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-xs flex items-center gap-2.5 animate-fade-in">
              <AlertCircle className="w-5 h-5 flex-shrink-0" />
              <span>{error}</span>
            </div>
          )}

          {/* STEP 1: Enter Email */}
          {step === 1 && (
            <form onSubmit={handleRequestOtp} className="space-y-5">
              <div>
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-2">
                  {t('auth.email', { defaultValue: 'Email Address' })}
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
                    placeholder={t('auth.emailPlaceholder')}
                    className="w-full pl-11 pr-4 py-3 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all"
                  />
                </div>
              </div>

              <Button
                type="submit"
                variant="primary"
                size="lg"
                className="w-full justify-center shadow-lg shadow-emerald-700/20"
                isLoading={isSubmitting}
                icon={ArrowRight}
              >
                {t('auth.forgot.sendCode')}
              </Button>

              <div className="text-center pt-2">
                <Link
                  to="/login"
                  className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-emerald-700 transition-colors"
                >
                  <ArrowLeft className="w-3.5 h-3.5" />
                  {t('auth.forgot.returnToSignIn')}
                </Link>
              </div>
            </form>
          )}

          {/* STEP 2: Enter 6-digit OTP */}
          {step === 2 && (
            <form onSubmit={handleVerifyOtp} className="space-y-6">
              <div>
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-3 text-center">
                  {t('auth.forgot.otpLabel')}
                </label>
                <div className="flex items-center justify-between gap-2 sm:gap-3" onPaste={handleOtpPaste}>
                  {otp.map((digit, idx) => (
                    <input
                      key={idx}
                      ref={(el) => (inputRefs.current[idx] = el)}
                      type="text"
                      inputMode="numeric"
                      maxLength={1}
                      value={digit}
                      onChange={(e) => handleOtpChange(idx, e.target.value)}
                      onKeyDown={(e) => handleOtpKeyDown(idx, e.target.value ? e : e)}
                      aria-label={t('auth.forgot.otpDigitAria', { index: idx + 1 })}
                      className="w-12 h-14 sm:w-14 sm:h-16 text-center text-xl sm:text-2xl font-bold bg-white border-2 border-slate-200 rounded-xl text-slate-900 focus:border-emerald-600 focus:ring-2 focus:ring-emerald-500/30 focus:outline-none transition-all shadow-sm"
                      required
                    />
                  ))}
                </div>
              </div>

              <Button
                type="submit"
                variant="primary"
                size="lg"
                className="w-full justify-center shadow-lg shadow-emerald-700/20"
                isLoading={isSubmitting}
                icon={ShieldCheck}
              >
                {t('auth.forgot.verifyCode')}
              </Button>

              <div className="flex items-center justify-between text-xs text-slate-500 pt-1">
                <button
                  type="button"
                  onClick={() => {
                    setStep(1);
                    setError('');
                  }}
                  className="hover:text-slate-800 font-medium inline-flex items-center gap-1"
                >
                  <ArrowLeft className="w-3 h-3" />
                  {t('auth.forgot.changeEmail')}
                </button>

                {cooldown > 0 ? (
                  <span className="text-slate-400 font-mono">
                    {t('auth.forgot.resendIn', { seconds: cooldown })}
                  </span>
                ) : (
                  <button
                    type="button"
                    onClick={() => handleRequestOtp()}
                    disabled={isSubmitting}
                    className="text-emerald-700 hover:text-emerald-800 font-bold inline-flex items-center gap-1"
                  >
                    <RotateCcw className="w-3 h-3" />
                    {t('auth.forgot.resendCode')}
                  </button>
                )}
              </div>
            </form>
          )}

          {/* STEP 3: Reset Password */}
          {step === 3 && (
            <form onSubmit={handleResetPassword} className="space-y-5">
              <div>
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-2">
                  {t('profile.form.newPassword')}
                </label>
                <div className="relative">
                  <Lock className="w-5 h-5 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type={showPassword ? 'text' : 'password'}
                    required
                    value={newPassword}
                    onChange={(e) => {
                      setNewPassword(e.target.value);
                      setError('');
                    }}
                    placeholder={t('auth.passwordPlaceholder')}
                    className="w-full pl-11 pr-12 py-3 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all"
                  />
                  <button
                    type="button"
                    onClick={() => setShowPassword((v) => !v)}
                    aria-label={showPassword ? t('auth.hidePassword') : t('auth.showPassword')}
                    className="absolute right-3.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 p-1"
                  >
                    {showPassword ? <EyeOff className="w-5 h-5" /> : <Eye className="w-5 h-5" />}
                  </button>
                </div>
              </div>

              <div>
                <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-2">
                  {t('profile.form.confirmNewPassword')}
                </label>
                <div className="relative">
                  <Lock className="w-5 h-5 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type={showConfirmPassword ? 'text' : 'password'}
                    required
                    value={confirmPassword}
                    onChange={(e) => {
                      setConfirmPassword(e.target.value);
                      setError('');
                    }}
                    placeholder={t('auth.passwordPlaceholder')}
                    className="w-full pl-11 pr-12 py-3 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all"
                  />
                  <button
                    type="button"
                    onClick={() => setShowConfirmPassword((v) => !v)}
                    aria-label={showConfirmPassword ? t('auth.hidePassword') : t('auth.showPassword')}
                    className="absolute right-3.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600 p-1"
                  >
                    {showConfirmPassword ? <EyeOff className="w-5 h-5" /> : <Eye className="w-5 h-5" />}
                  </button>
                </div>
              </div>

              {/* Requirement indicators */}
              <div className="p-3 bg-slate-100 rounded-xl space-y-1 text-xs">
                <div className={`flex items-center gap-1.5 ${newPassword.length >= 6 ? 'text-emerald-700 font-semibold' : 'text-slate-500'}`}>
                  <CheckCircle2 className="w-3.5 h-3.5" />
                  <span>{t('auth.forgot.ruleLength6')}</span>
                </div>
                <div className={`flex items-center gap-1.5 ${newPassword && newPassword === confirmPassword ? 'text-emerald-700 font-semibold' : 'text-slate-500'}`}>
                  <CheckCircle2 className="w-3.5 h-3.5" />
                  <span>{t('auth.forceChange.ruleMatch')}</span>
                </div>
              </div>

              <Button
                type="submit"
                variant="primary"
                size="lg"
                className="w-full justify-center shadow-lg shadow-emerald-700/20"
                isLoading={isSubmitting}
                icon={CheckCircle2}
              >
                {t('auth.forgot.resetPassword')}
              </Button>
            </form>
          )}

          {/* STEP 4: Success Screen */}
          {step === 4 && (
            <div className="text-center py-6 space-y-6 animate-fade-in">
              <div className="w-16 h-16 rounded-full bg-emerald-100 text-emerald-700 flex items-center justify-center mx-auto shadow-inner">
                <CheckCircle2 className="w-10 h-10" />
              </div>
              <div className="space-y-2">
                <h3 className="text-xl font-bold text-slate-900">{t('auth.forgot.changedHeading')}</h3>
                <p className="text-sm text-slate-500">
                  {t('auth.forgot.changedDesc')}
                </p>
              </div>

              <Button
                type="button"
                variant="primary"
                size="lg"
                className="w-full justify-center"
                onClick={() => navigate('/login', { replace: true })}
                icon={ArrowRight}
              >
                {t('auth.forgot.signInNow')}
              </Button>
            </div>
          )}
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
          <span className="text-xs text-emerald-300/60 font-mono">{t('auth.forgot.securityBadge')}</span>
        </div>

        <div className="relative z-10 space-y-6 max-w-lg">
          <div className="inline-flex p-3 rounded-2xl bg-emerald-800/40 border border-emerald-700/50 text-emerald-300 mb-2">
            <Trees className="w-8 h-8" />
          </div>
          <h1 className="text-4xl font-extrabold tracking-tight text-white leading-tight">
            {t('auth.forgot.heroTitle')}
          </h1>
          <p className="text-emerald-200/80 text-sm leading-relaxed">
            {t('auth.forgot.heroDesc')}
          </p>

          <div className="grid grid-cols-2 gap-4 pt-4 border-t border-emerald-800/60">
            <div>
              <p className="text-2xl font-black text-white">{t('auth.forgot.statLifetimeVal')}</p>
              <p className="text-xs text-emerald-300/80 mt-0.5">{t('auth.forgot.statLifetimeLabel')}</p>
            </div>
            <div>
              <p className="text-2xl font-black text-white">{t('auth.forgot.statEncryptionVal')}</p>
              <p className="text-xs text-emerald-300/80 mt-0.5">{t('auth.forgot.statEncryptionLabel')}</p>
            </div>
          </div>
        </div>

        <div className="relative z-10 text-xs text-emerald-300/60 flex items-center justify-between">
          <span>{t('auth.copyright', { defaultValue: '© 2026 Carbon Tracker' })}</span>
          <span>{t('auth.environmentFirst', { defaultValue: 'Environment First' })}</span>
        </div>
      </div>
    </div>
  );
};

export default ForgotPasswordPage;
