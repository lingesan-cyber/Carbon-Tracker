import React from 'react';
import { Link } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import { Leaf, ArrowLeft } from 'lucide-react';
import Button from '../components/common/Button';

const NotFoundPage = () => {
  const { t } = useTranslation();

  return (
    <div className="min-h-screen flex items-center justify-center bg-slate-50 p-6 text-center">
      <div className="max-w-md w-full bg-white p-8 rounded-3xl border border-slate-200 shadow-xl space-y-5">
        <div className="w-16 h-16 rounded-2xl bg-emerald-50 text-emerald-600 flex items-center justify-center mx-auto shadow-sm">
          <Leaf className="w-8 h-8" />
        </div>
        <div>
          <h1 className="text-4xl font-extrabold text-slate-900">404</h1>
          <h2 className="text-lg font-bold text-slate-800 mt-1">{t('notFound.title')}</h2>
          <p className="text-xs text-slate-500 mt-2">
            {t('notFound.desc')}
          </p>
        </div>
        <Link to="/dashboard" className="inline-block w-full">
          <Button variant="primary" size="md" className="w-full" icon={ArrowLeft}>
            {t('notFound.returnDashboard')}
          </Button>
        </Link>
      </div>
    </div>
  );
};

export default NotFoundPage;
