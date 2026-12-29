import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import PWAInstallButton from '../components/PWAInstallButton';
import {
  Activity,
  ArrowDownRight,
  ArrowRight,
  Award,
  BarChart3,
  Calculator,
  CalendarDays,
  Car,
  CheckCircle2,
  ChevronRight,
  Globe2,
  Leaf,
  LineChart,
  LockKeyhole,
  Menu,
  Route,
  ShieldCheck,
  ShoppingBag,
  Sparkles,
  Target,
  TrendingDown,
  Trash2,
  Utensils,
  X,
  Zap,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import LanguageSelector from '../components/common/LanguageSelector';
import Earth3D from '../components/landing/Earth3D';

function LayersIcon({ className }) {
  return <BarChart3 className={className} />;
}

const Logo = ({ light = false }) => {
  const { t } = useTranslation();
  return (
    <div className="flex items-center gap-2.5 group">
      <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-gradient-to-tr from-emerald-600 via-emerald-500 to-teal-400 text-white shadow-glow transition-transform duration-300 group-hover:scale-105">
        <Leaf className="h-5 w-5 -rotate-12" />
      </div>
      <div>
        <span className={`block text-lg font-extrabold tracking-tight ${light ? 'text-white' : 'text-slate-900'}`}>
          Carbon Tracker
        </span>
        <span className="block text-[10px] font-semibold uppercase tracking-[0.18em] text-emerald-400">
          {t('landing.brandTagline')}
        </span>
      </div>
    </div>
  );
};

const SectionHeading = ({ eyebrow, title, description, light = false, align = 'center' }) => (
  <div className={`max-w-2xl ${align === 'center' ? 'mx-auto text-center' : 'text-left'}`}>
    <span
      className={`mb-3 inline-flex items-center gap-1.5 rounded-full border px-3.5 py-1 text-[11px] font-bold uppercase tracking-[0.16em] ${light
        ? 'border-emerald-500/30 bg-emerald-950/60 text-emerald-300'
        : 'border-emerald-200 bg-emerald-50 text-emerald-700'
        }`}
    >
      <Sparkles className="h-3.5 w-3.5 text-emerald-400" />
      {eyebrow}
    </span>
    <h2
      className={`text-3xl font-extrabold tracking-tight sm:text-4xl lg:text-5xl ${light ? 'text-white' : 'text-slate-900'
        }`}
    >
      {title}
    </h2>
    <p className={`mt-4 text-sm leading-7 sm:text-base ${light ? 'text-emerald-100/70' : 'text-slate-500'}`}>
      {description}
    </p>
  </div>
);

const LandingPage = () => {
  const { t } = useTranslation();
  const [isMenuOpen, setIsMenuOpen] = useState(false);
  const [scrolled, setScrolled] = useState(false);

  useEffect(() => {
    const originalBg = document.body.style.backgroundColor;
    document.body.style.backgroundColor = '#03140d';
    return () => {
      document.body.style.backgroundColor = originalBg;
    };
  }, []);

  useEffect(() => {
    const handleScroll = () => {
      setScrolled(window.scrollY > 20);
    };
    window.addEventListener('scroll', handleScroll, { passive: true });
    return () => window.removeEventListener('scroll', handleScroll);
  }, []);

  const closeMenu = () => setIsMenuOpen(false);

  const navigationItems = [
    { label: t('landing.home'), href: '#home' },
    { label: t('landing.about'), href: '#about' },
    { label: t('landing.features'), href: '#features' },
    { label: t('landing.howItWorks'), href: '#how-it-works' },
    { label: t('landing.benefits'), href: '#benefits' },
  ];

  const featureItems = [
    {
      title: t('landing.feat1Title'),
      description: t('landing.feat1Desc'),
      icon: Calculator,
      tag: t('landing.feat1Tag'),
    },
    {
      title: t('landing.feat2Title'),
      description: t('landing.feat2Desc'),
      icon: Activity,
      tag: t('landing.feat2Tag'),
    },
    {
      title: t('landing.feat3Title'),
      description: t('landing.feat3Desc'),
      icon: BarChart3,
      tag: t('landing.feat3Tag'),
    },
    {
      title: t('landing.feat4Title'),
      description: t('landing.feat4Desc'),
      icon: Target,
      tag: t('landing.feat4Tag'),
    },
    {
      title: t('landing.feat5Title'),
      description: t('landing.feat5Desc'),
      icon: LineChart,
      tag: t('landing.feat5Tag'),
    },
    {
      title: t('landing.feat6Title'),
      description: t('landing.feat6Desc'),
      icon: Award,
      tag: t('landing.feat6Tag'),
    },
    {
      title: t('landing.feat7Title'),
      description: t('landing.feat7Desc'),
      icon: LayersIcon,
      tag: t('landing.feat7Tag'),
    },
  ];

  const categoryItems = [
    { label: t('categories.TRANSPORTATION'), icon: Car },
    { label: t('categories.ENERGY'), icon: Zap },
    { label: t('categories.FOOD'), icon: Utensils },
    { label: t('categories.WASTE'), icon: Trash2 },
    { label: t('categories.SHOPPING'), icon: ShoppingBag },
  ];

  const previewTrend = [
    { day: t('routines.weekdays.monday'), emissions: 7.8 },
    { day: t('routines.weekdays.tuesday'), emissions: 6.4 },
    { day: t('routines.weekdays.wednesday'), emissions: 7.1 },
    { day: t('routines.weekdays.thursday'), emissions: 5.2 },
    { day: t('routines.weekdays.friday'), emissions: 6.1 },
    { day: t('routines.weekdays.saturday'), emissions: 4.7 },
    { day: t('routines.weekdays.sunday'), emissions: 4.2 },
  ];

  return (
    <div className="min-h-screen w-full min-w-full m-0 p-0 overflow-x-hidden bg-[#03140d] text-slate-100 selection:bg-emerald-500 selection:text-white">
      {/* ======================================================== */}
      {/* 1. STICKY NAVIGATION BAR                                 */}
      {/* ======================================================== */}
      <header
        className={`fixed inset-x-0 top-0 z-50 transition-all duration-300 ${scrolled
          ? 'border-b border-emerald-500/10 bg-[#02180f]/85 shadow-lg shadow-black/30 backdrop-blur-xl'
          : 'border-b border-transparent bg-transparent'
          }`}
      >
        <div className="mx-auto flex max-w-7xl items-center justify-between px-5 py-3.5 sm:px-8 lg:px-10">
          <a href="#home" onClick={closeMenu} aria-label={t('landing.aria.home')}>
            <Logo light />
          </a>

          {/* Desktop Navigation */}
          <nav className="hidden items-center gap-7 lg:flex" aria-label={t('landing.aria.primaryNav')}>
            {navigationItems.map((item) => (
              <a
                key={item.href}
                href={item.href}
                className="text-sm font-medium text-slate-300 transition-colors hover:text-emerald-300"
              >
                {item.label}
              </a>
            ))}
          </nav>

          {/* Action CTAs & Language Selector */}
          <div className="hidden items-center gap-3.5 lg:flex">
            <LanguageSelector />
            <Link
              to="/login"
              className="rounded-xl px-4 py-2.5 text-sm font-semibold text-slate-200 transition-colors hover:bg-white/10 hover:text-white"
            >
              {t('landing.signIn')}
            </Link>
            <Link
              to="/register"
              className="rounded-xl bg-gradient-to-r from-emerald-600 to-emerald-500 px-4 py-2.5 text-sm font-bold text-white shadow-lg shadow-emerald-950/40 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-glow"
            >
              {t('landing.register')}
            </Link>
          </div>

          {/* Mobile Menu Button */}
          <div className="flex items-center gap-2 lg:hidden">
            <LanguageSelector />
            <button
              type="button"
              className="rounded-lg p-2 text-emerald-200 hover:bg-white/10"
              onClick={() => setIsMenuOpen((open) => !open)}
              aria-label={isMenuOpen ? t('landing.aria.closeMenu') : t('landing.aria.openMenu')}
              aria-expanded={isMenuOpen}
            >
              {isMenuOpen ? <X className="h-6 w-6" /> : <Menu className="h-6 w-6" />}
            </button>
          </div>
        </div>

        {/* Mobile Navigation Drawer */}
        {isMenuOpen && (
          <nav className="border-t border-emerald-900/60 bg-[#02180f] px-5 pb-5 pt-3 lg:hidden" aria-label={t('landing.aria.mobileNav')}>
            {navigationItems.map((item) => (
              <a
                key={item.href}
                href={item.href}
                onClick={closeMenu}
                className="block rounded-lg px-3 py-3 text-sm font-semibold text-slate-200 hover:bg-emerald-900/40 hover:text-white"
              >
                {item.label}
              </a>
            ))}
            <div className="mt-3 flex gap-2 border-t border-emerald-900/60 pt-4">
              <Link
                to="/login"
                onClick={closeMenu}
                className="flex-1 rounded-xl border border-emerald-800 px-4 py-2.5 text-center text-sm font-semibold text-emerald-200"
              >
                {t('landing.signIn')}
              </Link>
              <Link
                to="/register"
                onClick={closeMenu}
                className="flex-1 rounded-xl bg-emerald-500 px-4 py-2.5 text-center text-sm font-bold text-white shadow-md shadow-emerald-900"
              >
                {t('landing.register')}
              </Link>
            </div>
          </nav>
        )}
      </header>

      <main>
        {/* ======================================================== */}
        {/* 2. HERO SECTION WITH 3D ROTATING EARTH                   */}
        {/* ======================================================== */}
        <section
          id="home"
          className="relative w-full min-h-[760px] lg:min-h-[820px] overflow-hidden pt-28 pb-16 text-white flex items-center bg-[#03140d]"
        >
          {/* Subtle Ambient Radial Lighting spanning full width */}
          <div className="absolute inset-0 w-full h-full bg-[radial-gradient(ellipse_80%_80%_at_75%_40%,rgba(16,185,129,0.16),transparent_65%),linear-gradient(180deg,#03140d_0%,#041d13_55%,#03140d_100%)] pointer-events-none" />
          <div className="absolute top-1/4 -left-20 w-96 h-96 bg-emerald-600/10 rounded-full blur-3xl pointer-events-none" />

          <div className="relative mx-auto w-full max-w-7xl px-5 sm:px-8 lg:px-10 z-10">
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-10 lg:gap-8 items-center">
              {/* Left Column: Headlines & Action CTAs (7 columns) */}
              <div className="lg:col-span-7 max-w-2xl animate-fade-in flex flex-col justify-center">
                <div className="mb-6 inline-flex items-center gap-2 rounded-full border border-emerald-400/30 bg-emerald-950/70 px-4 py-2 text-xs font-semibold text-emerald-300 backdrop-blur-md shadow-sm w-fit">
                  <ShieldCheck className="h-4 w-4 text-emerald-400" />
                  <span>{t('landing.heroBadge')}</span>
                </div>

                <h1 className="text-4xl font-black leading-[1.08] tracking-tight text-white sm:text-6xl lg:text-7xl">
                  {t('landing.heroTitle')}{' '}
                  <span className="block mt-2 text-transparent bg-clip-text bg-gradient-to-r from-emerald-400 via-teal-300 to-emerald-200">
                    {t('landing.heroTitleHighlight')}
                  </span>
                </h1>

                <p className="mt-6 max-w-xl text-base leading-7 text-emerald-100/80 sm:text-lg">
                  {t('landing.heroDesc')}
                </p>

                {/* CTAs */}
                <div className="mt-8 flex flex-col gap-3.5 sm:flex-row">
                  <Link
                    to="/register"
                    className="inline-flex items-center justify-center gap-2 rounded-xl bg-gradient-to-r from-emerald-500 to-emerald-600 px-6 py-3.5 text-sm font-bold text-white shadow-xl shadow-emerald-950/60 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-glow"
                  >
                    {t('landing.getStarted')} <ArrowRight className="h-4 w-4" />
                  </Link>
                  <a
                    href="#features"
                    className="inline-flex items-center justify-center gap-2 rounded-xl border border-emerald-500/30 bg-emerald-950/40 px-6 py-3.5 text-sm font-bold text-white backdrop-blur-sm transition-all duration-200 hover:-translate-y-0.5 hover:bg-emerald-900/40"
                  >
                    {t('landing.exploreFeatures')} <ChevronRight className="h-4 w-4 text-emerald-400" />
                  </a>
                  <PWAInstallButton />
                </div>

                {/* Key Trust & Methodology Badges */}
                <div className="mt-10 flex flex-wrap gap-x-6 gap-y-3 text-xs font-medium text-emerald-100/70">
                  <span className="flex items-center gap-2">
                    <CheckCircle2 className="h-4 w-4 text-emerald-400" />
                    {t('landing.activityBasedInsights')}
                  </span>
                  <span className="flex items-center gap-2">
                    <CheckCircle2 className="h-4 w-4 text-emerald-400" />
                    {t('landing.privateByDesign')}
                  </span>
                  <span className="flex items-center gap-2">
                    <CheckCircle2 className="h-4 w-4 text-emerald-400" />
                    {t('landing.ghgProtocolBadge')}
                  </span>
                </div>
              </div>

              {/* Right Column: 3D Rotating Earth Experience (5 columns) */}
              <div className="lg:col-span-5 flex items-center justify-center relative w-full">
                <div className="w-full max-w-[420px] sm:max-w-[480px] lg:max-w-[520px] aspect-square flex items-center justify-center relative">
                  <Earth3D className="w-full h-full" />
                </div>
              </div>
            </div>
          </div>

          {/* Scroll Down Indicator */}
          <a
            href="#about"
            className="absolute bottom-5 left-1/2 -translate-x-1/2 text-emerald-300/70 transition-colors hover:text-white"
            aria-label={t('landing.aria.scrollToAbout')}
          >
            <ChevronRight className="h-6 w-6 rotate-90 animate-bounce" />
          </a>
        </section>

        {/* ======================================================== */}
        {/* 3. ABOUT SECTION                                         */}
        {/* ======================================================== */}
        <section id="about" className="scroll-mt-20 bg-[#041a11] px-5 py-20 sm:px-8 lg:px-10 lg:py-28 border-t border-emerald-900/30">
          <div className="mx-auto grid max-w-7xl items-center gap-12 lg:grid-cols-[0.85fr_1.15fr]">
            {/* Visual Narrative Feature Card */}
            <div className="relative">
              <div className="absolute -left-5 -top-5 h-32 w-32 rounded-full bg-emerald-500/10 blur-2xl pointer-events-none" />
              <div className="relative overflow-hidden rounded-3xl bg-gradient-to-br from-emerald-950 via-emerald-900/60 to-forest-900 p-7 text-white shadow-card border border-emerald-800/60 sm:p-10">
                <div className="mb-10 flex items-center justify-between">
                  <div className="rounded-2xl bg-emerald-500/20 p-3 text-emerald-300">
                    <Leaf className="h-8 w-8" />
                  </div>
                  <span className="rounded-full border border-emerald-500/30 bg-emerald-950/60 px-3 py-1.5 text-[10px] font-bold uppercase tracking-wider text-emerald-300">
                    {t('landing.aboutCardBadge')}
                  </span>
                </div>
                <p className="max-w-sm text-2xl font-bold leading-tight sm:text-3xl">
                  {t('landing.aboutCardTitle')}
                </p>
                <div className="mt-10 grid grid-cols-3 gap-3 border-t border-emerald-800/60 pt-5 text-center">
                  <div>
                    <p className="text-2xl font-black text-white">01</p>
                    <p className="mt-1 text-[10px] uppercase tracking-wider text-emerald-300/80">{t('landing.track')}</p>
                  </div>
                  <div>
                    <p className="text-2xl font-black text-white">02</p>
                    <p className="mt-1 text-[10px] uppercase tracking-wider text-emerald-300/80">{t('landing.understand')}</p>
                  </div>
                  <div>
                    <p className="text-2xl font-black text-white">03</p>
                    <p className="mt-1 text-[10px] uppercase tracking-wider text-emerald-300/80">{t('landing.improve')}</p>
                  </div>
                </div>
              </div>
            </div>

            {/* Content Details */}
            <div>
              <span className="mb-3 inline-flex rounded-full border border-emerald-500/30 bg-emerald-950/60 px-3.5 py-1 text-[11px] font-bold uppercase tracking-[0.16em] text-emerald-300">
                {t('landing.aboutBadge')}
              </span>
              <h2 className="text-3xl font-extrabold tracking-tight text-white sm:text-4xl lg:text-5xl">
                {t('landing.aboutHeadline')}
              </h2>
              <p className="mt-5 text-base leading-8 text-emerald-100/70">
                {t('landing.aboutDesc')}
              </p>
              <div className="mt-7 space-y-3.5">
                {[t('landing.aboutBullet1'), t('landing.aboutBullet2'), t('landing.aboutBullet3')].map((item, idx) => (
                  <div key={idx} className="flex items-center gap-3 text-sm font-semibold text-emerald-50">
                    <span className="rounded-full bg-emerald-500/20 p-1 text-emerald-400">
                      <CheckCircle2 className="h-4 w-4" />
                    </span>
                    {item}
                  </div>
                ))}
              </div>
            </div>
          </div>
        </section>

        {/* ======================================================== */}
        {/* 4. FEATURES SECTION                                      */}
        {/* ======================================================== */}
        <section id="features" className="scroll-mt-20 bg-[#03140d] px-5 py-20 sm:px-8 lg:px-10 lg:py-28 border-t border-emerald-900/30">
          <SectionHeading
            light
            eyebrow={t('landing.featuresEyebrow')}
            title={t('landing.featuresTitle')}
            description={t('landing.featuresDesc')}
          />

          <div className="mx-auto mt-14 grid max-w-7xl gap-4 sm:grid-cols-2 lg:grid-cols-4">
            {featureItems.map((feature) => {
              const Icon = feature.icon;
              return (
                <article
                  key={feature.title}
                  className="group rounded-2xl border border-emerald-900/50 bg-[#052317]/60 p-6 shadow-sm backdrop-blur-sm transition-all duration-300 hover:-translate-y-1 hover:border-emerald-500/50 hover:bg-[#072f1f]"
                >
                  <div className="mb-4 flex items-center justify-between">
                    <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-emerald-500/15 text-emerald-400 border border-emerald-500/20">
                      <Icon className="h-5 w-5" />
                    </div>
                    <span className="text-[10px] font-bold uppercase tracking-wider text-emerald-400/80 bg-emerald-950/80 px-2 py-0.5 rounded-md border border-emerald-800/40">
                      {feature.tag}
                    </span>
                  </div>
                  <h3 className="text-base font-bold tracking-tight text-white">{feature.title}</h3>
                  <p className="mt-2 text-sm leading-6 text-emerald-100/70">{feature.description}</p>
                  <div className="mt-5 flex items-center gap-1 text-xs font-bold text-emerald-400 opacity-0 transition-opacity group-hover:opacity-100">
                    {t('landing.exploreCapability')} <ArrowRight className="h-3.5 w-3.5" />
                  </div>
                </article>
              );
            })}
          </div>

          {/* 5 Core Emission Categories Banner */}
          <div className="mx-auto mt-8 grid max-w-7xl gap-3 sm:grid-cols-2 lg:grid-cols-5">
            {categoryItems.map((item) => {
              const Icon = item.icon;
              return (
                <div
                  key={item.label}
                  className="flex items-center gap-3 rounded-xl border border-emerald-900/40 bg-[#042015]/60 px-4 py-3 text-xs font-semibold text-slate-200"
                >
                  <span className="rounded-lg p-2 bg-emerald-500/15 text-emerald-400 border border-emerald-500/20">
                    <Icon className="h-4 w-4" />
                  </span>
                  <span>{item.label}</span>
                </div>
              );
            })}
          </div>
        </section>

        {/* ======================================================== */}
        {/* 5. HOW IT WORKS SECTION                                  */}
        {/* ======================================================== */}
        <section id="how-it-works" className="scroll-mt-20 bg-[#041a11] px-5 py-20 sm:px-8 lg:px-10 lg:py-28 border-t border-emerald-900/30">
          <SectionHeading
            light
            eyebrow={t('landing.howItWorksEyebrow')}
            title={t('landing.howItWorksTitle')}
            description={t('landing.howItWorksDesc')}
          />

          <div className="relative mx-auto mt-16 grid max-w-6xl gap-6 md:grid-cols-3">
            <div className="absolute left-[17%] right-[17%] top-12 hidden border-t border-dashed border-emerald-700/40 md:block pointer-events-none" />
            {[
              { number: '01', title: t('landing.step1Title'), description: t('landing.step1Desc'), icon: Route },
              { number: '02', title: t('landing.step2Title'), description: t('landing.step2Desc'), icon: Calculator },
              { number: '03', title: t('landing.step3Title'), description: t('landing.step3Desc'), icon: TrendingDown },
            ].map((step) => {
              const Icon = step.icon;
              return (
                <article
                  key={step.number}
                  className="relative rounded-2xl border border-emerald-900/60 bg-[#052418]/80 p-7 text-center shadow-md backdrop-blur-sm transition-all duration-300 hover:border-emerald-500/40 hover:-translate-y-1"
                >
                  <div className="relative mx-auto mb-5 flex h-14 w-14 items-center justify-center rounded-2xl bg-gradient-to-tr from-emerald-600 to-emerald-500 text-white shadow-lg shadow-emerald-950/60">
                    <Icon className="h-6 w-6" />
                    <span className="absolute -right-2 -top-2 rounded-full bg-emerald-950 border border-emerald-400 px-2 py-0.5 text-[10px] font-black text-emerald-300 shadow-sm">
                      {step.number}
                    </span>
                  </div>
                  <h3 className="text-lg font-bold text-white">{step.title}</h3>
                  <p className="mt-3 text-sm leading-6 text-emerald-100/70">{step.description}</p>
                </article>
              );
            })}
          </div>
        </section>

        {/* ======================================================== */}
        {/* 6. INTERACTIVE DASHBOARD PREVIEW                         */}
        {/* ======================================================== */}
        <section className="bg-[#03140d] px-5 py-20 sm:px-8 lg:px-10 lg:py-28 border-t border-emerald-900/30">
          <div className="mx-auto max-w-7xl">
            <div className="mb-8 flex flex-col justify-between gap-4 sm:flex-row sm:items-end">
              <div>
                <span className="mb-3 inline-flex rounded-full border border-emerald-500/30 bg-emerald-950/60 px-3.5 py-1 text-[11px] font-bold uppercase tracking-[0.16em] text-emerald-300">
                  {t('landing.previewEyebrow')}
                </span>
                <h2 className="text-3xl font-extrabold tracking-tight text-white sm:text-4xl lg:text-5xl">
                  {t('landing.previewTitle')}
                </h2>
                <p className="mt-3 max-w-xl text-sm leading-6 text-emerald-100/70">
                  {t('landing.previewDesc')}
                </p>
              </div>
              <span className="inline-flex w-fit items-center gap-2 rounded-full border border-emerald-600/40 bg-emerald-950/80 px-3.5 py-2 text-xs font-semibold text-emerald-300">
                <LockKeyhole className="h-3.5 w-3.5 text-emerald-400" /> {t('landing.sampleBadge')}
              </span>
            </div>

            <div className="grid gap-6 lg:grid-cols-[0.95fr_1.35fr]">
              {/* 4 Stat Cards */}
              <div className="grid grid-cols-2 gap-3.5">
                {[
                  {
                    label: t('dashboard.totalEmissions'),
                    value: '128.4',
                    unit: t('common.kgCO2e'),
                    icon: Globe2,
                    highlight: true,
                  },
                  {
                    label: t('dashboard.dailyEmissions'),
                    value: '6.2',
                    unit: t('common.kgCO2e'),
                    icon: CalendarDays,
                    highlight: false,
                  },
                  {
                    label: t('dashboard.weeklyEmissions'),
                    value: '42.8',
                    unit: t('common.kgCO2e'),
                    icon: BarChart3,
                    highlight: false,
                  },
                  {
                    label: t('dashboard.monthlyEmissions'),
                    value: '128.4',
                    unit: t('common.kgCO2e'),
                    icon: TrendingDown,
                    highlight: false,
                  },
                ].map((stat) => {
                  const Icon = stat.icon;
                  return (
                    <div
                      key={stat.label}
                      className={`rounded-2xl border p-5 shadow-sm transition-all duration-200 ${stat.highlight
                        ? 'border-emerald-700 bg-gradient-to-br from-emerald-950 via-emerald-900 to-forest-900 text-white shadow-card'
                        : 'border-emerald-900/60 bg-[#052418]/60 text-white'
                        }`}
                    >
                      <div className="flex items-start justify-between gap-2">
                        <div>
                          <p className="text-[10px] font-bold uppercase tracking-wider text-emerald-300/80">
                            {stat.label}
                          </p>
                          <p className="mt-3 text-2xl font-black">{stat.value}</p>
                          <p className="mt-1 text-xs text-emerald-200/70">{stat.unit}</p>
                        </div>
                        <Icon className="h-5 w-5 text-emerald-400" />
                      </div>
                      <div className="mt-4 border-t border-emerald-900/60 pt-3 text-[11px] text-emerald-300">
                        <ArrowDownRight className="mr-1 inline h-3.5 w-3.5" /> {t('landing.trendingLower')}
                      </div>
                    </div>
                  );
                })}
              </div>

              {/* Sample Analytics Chart */}
              <div className="rounded-2xl border border-emerald-900/60 bg-[#052418]/60 p-5 shadow-sm sm:p-6 backdrop-blur-sm">
                <div className="flex items-center justify-between">
                  <div>
                    <h3 className="font-bold text-white">{t('landing.emissionAnalytics')}</h3>
                    <p className="mt-1 text-xs text-emerald-100/70">{t('landing.sampleWeeklyTrend')}</p>
                  </div>
                  <div className="rounded-xl bg-emerald-500/15 p-2 text-emerald-400 border border-emerald-500/20">
                    <LineChart className="h-5 w-5" />
                  </div>
                </div>

                <div className="mt-4 h-56 w-full">
                  <ResponsiveContainer width="100%" height="100%">
                    <AreaChart data={previewTrend} margin={{ top: 10, right: 4, left: -24, bottom: 0 }}>
                      <defs>
                        <linearGradient id="landingPreviewGradient" x1="0" y1="0" x2="0" y2="1">
                          <stop offset="5%" stopColor="#10b981" stopOpacity={0.4} />
                          <stop offset="95%" stopColor="#10b981" stopOpacity={0} />
                        </linearGradient>
                      </defs>
                      <CartesianGrid strokeDasharray="3 3" stroke="#063826" vertical={false} />
                      <XAxis dataKey="day" tick={{ fill: '#6ee7b7', fontSize: 11 }} axisLine={{ stroke: '#064e3b' }} tickLine={false} />
                      <YAxis tick={{ fill: '#6ee7b7', fontSize: 11 }} axisLine={false} tickLine={false} />
                      <Tooltip
                        contentStyle={{
                          backgroundColor: '#02180f',
                          borderRadius: '12px',
                          border: '1px solid #059669',
                          color: '#fff',
                          fontSize: '12px',
                        }}
                      />
                      <Area
                        type="monotone"
                        dataKey="emissions"
                        name={t('common.kgCO2e')}
                        stroke="#10b981"
                        strokeWidth={2.5}
                        fill="url(#landingPreviewGradient)"
                      />
                    </AreaChart>
                  </ResponsiveContainer>
                </div>

                <div className="mt-4 flex items-center justify-between border-t border-emerald-900/60 pt-4 text-xs">
                  <span className="flex items-center gap-1.5 text-emerald-200/70">
                    <span className="h-2 w-2 rounded-full bg-emerald-400" /> {t('landing.lowerIsLighter')}
                  </span>
                  <span className="font-semibold text-emerald-300">{t('landing.goalProgressSample')}</span>
                </div>
              </div>
            </div>
          </div>
        </section>

        {/* ======================================================== */}
        {/* 7. BENEFITS SECTION                                      */}
        {/* ======================================================== */}
        <section id="benefits" className="scroll-mt-20 bg-[#041a11] px-5 py-20 text-white sm:px-8 lg:px-10 lg:py-28 border-t border-emerald-900/30">
          <div className="mx-auto grid max-w-7xl items-center gap-12 lg:grid-cols-[1fr_0.95fr]">
            <div>
              <SectionHeading
                light
                align="left"
                eyebrow={t('landing.benefitsEyebrow')}
                title={t('landing.benefitsTitle')}
                description={t('landing.benefitsDesc')}
              />
              <div className="mt-9 grid gap-3 sm:grid-cols-2">
                {[
                  t('landing.benefit1'),
                  t('landing.benefit2'),
                  t('landing.benefit3'),
                  t('landing.benefit4'),
                  t('landing.benefit5'),
                ].map((benefit, idx) => (
                  <div
                    key={idx}
                    className="flex items-center gap-3 rounded-xl border border-emerald-800/60 bg-emerald-900/30 p-3.5 text-sm font-medium text-emerald-50 hover:border-emerald-500/50 transition-colors"
                  >
                    <CheckCircle2 className="h-5 w-5 flex-shrink-0 text-emerald-400" />
                    <span>{benefit}</span>
                  </div>
                ))}
              </div>
            </div>

            {/* Feedback Loop Feature Card */}
            <div className="relative rounded-3xl border border-emerald-800/60 bg-gradient-to-br from-emerald-950 via-emerald-900 to-forest-900 p-7 shadow-card sm:p-9">
              <div className="absolute right-8 top-8 rounded-full bg-emerald-500/15 p-3 text-emerald-300">
                <Sparkles className="h-6 w-6" />
              </div>
              <p className="text-sm font-semibold uppercase tracking-wider text-emerald-300">{t('landing.feedbackEyebrow')}</p>
              <h3 className="mt-4 max-w-sm text-3xl font-extrabold leading-tight text-white">{t('landing.feedbackTitle')}</h3>
              <div className="mt-10 space-y-5">
                {[
                  ['01', t('landing.noticeTitle'), t('landing.noticeDesc')],
                  ['02', t('landing.chooseTitle'), t('landing.chooseDesc')],
                  ['03', t('landing.growTitle'), t('landing.growDesc')],
                ].map(([number, title, description]) => (
                  <div key={number} className="flex items-start gap-4 border-t border-emerald-800/60 pt-5">
                    <span className="text-xs font-black text-emerald-400">{number}</span>
                    <div>
                      <p className="font-bold text-white">{title}</p>
                      <p className="mt-1 text-sm text-emerald-100/70">{description}</p>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </section>

        {/* ======================================================== */}
        {/* 8. FINAL CALL TO ACTION (CTA)                            */}
        {/* ======================================================== */}
        <section className="relative overflow-hidden bg-gradient-to-b from-[#03140d] to-[#02180f] px-5 py-24 sm:px-8 lg:px-10 border-t border-emerald-900/30 text-center">
          <div className="absolute inset-0 bg-[radial-gradient(circle_at_50%_50%,rgba(16,185,129,0.15),transparent_60%)] pointer-events-none" />

          <div className="relative mx-auto max-w-3xl">
            <div className="mx-auto mb-6 flex h-16 w-16 items-center justify-center rounded-2xl bg-gradient-to-tr from-emerald-600 to-teal-400 text-white shadow-glow">
              <Leaf className="h-8 w-8 -rotate-12" />
            </div>
            <h2 className="text-3xl font-black tracking-tight text-white sm:text-5xl lg:text-6xl">
              {t('landing.ctaTitle')}
            </h2>
            <p className="mx-auto mt-6 max-w-xl text-base leading-7 text-emerald-100/70 sm:text-lg">
              {t('landing.ctaDesc')}
            </p>
            <div className="mt-9 flex justify-center">
              <Link
                to="/register"
                className="inline-flex items-center gap-2 rounded-xl bg-gradient-to-r from-emerald-500 to-emerald-600 px-8 py-4 text-base font-bold text-white shadow-xl shadow-emerald-950/80 transition-all duration-200 hover:-translate-y-0.5 hover:shadow-glow"
              >
                {t('landing.getStartedNow')} <ArrowRight className="h-5 w-5" />
              </Link>
            </div>
          </div>
        </section>
      </main>

      {/* ======================================================== */}
      {/* 9. FOOTER                                                */}
      {/* ======================================================== */}
      <footer className="bg-[#02140d] px-5 py-12 text-white sm:px-8 lg:px-10 border-t border-emerald-950">
        <div className="mx-auto grid max-w-7xl gap-10 sm:grid-cols-2 lg:grid-cols-[1.4fr_1fr_1fr]">
          <div>
            <Logo light />
            <p className="mt-5 max-w-sm text-sm leading-6 text-emerald-100/60">
              {t('landing.footerDesc')}
            </p>
          </div>
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-emerald-400">{t('landing.explore')}</p>
            <div className="mt-4 grid gap-3 text-sm text-emerald-100/70">
              {navigationItems.slice(1).map((item) => (
                <a key={item.href} href={item.href} className="transition-colors hover:text-white">
                  {item.label}
                </a>
              ))}
            </div>
          </div>
          <div>
            <p className="text-xs font-bold uppercase tracking-wider text-emerald-400">{t('landing.account')}</p>
            <div className="mt-4 grid gap-3 text-sm text-emerald-100/70">
              <Link to="/login" className="transition-colors hover:text-white">
                {t('landing.signIn')}
              </Link>
              <Link to="/register" className="transition-colors hover:text-white">
                {t('landing.register')}
              </Link>
            </div>
          </div>
        </div>

        <div className="mx-auto mt-12 flex max-w-7xl flex-col gap-3 border-t border-emerald-900/40 pt-6 text-xs text-emerald-100/50 sm:flex-row sm:items-center sm:justify-between">
          <span>© {new Date().getFullYear()} Carbon Tracker. {t('landing.builtForFuture')}</span>
          <span className="flex items-center gap-1.5">
            <ShieldCheck className="h-3.5 w-3.5 text-emerald-400" /> {t('landing.yourJourneyYourData')}
          </span>
        </div>
      </footer>
    </div>
  );
};

export default LandingPage;
