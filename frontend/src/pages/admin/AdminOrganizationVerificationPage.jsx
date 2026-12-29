import React, { useCallback, useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  AlertCircle,
  Building2,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Clock,
  Eye,
  FileCheck2,
  RefreshCw,
  Search,
  XCircle,
} from 'lucide-react';
import Card from '../../components/common/Card';
import Button from '../../components/common/Button';
import { adminService } from '../../services/adminService';
import { formatDate } from '../../utils/emissionCalculator';

const STATUS_TABS = ['ALL', 'PENDING', 'APPROVED', 'REJECTED'];

const statusBadgeClass = (status) => {
  switch (status) {
    case 'APPROVED':
      return 'bg-emerald-100 text-emerald-800 border-emerald-200';
    case 'REJECTED':
      return 'bg-rose-100 text-rose-800 border-rose-200';
    default:
      return 'bg-amber-100 text-amber-800 border-amber-200';
  }
};

const AdminOrganizationVerificationPage = () => {
  const { t } = useTranslation();
  const navigate = useNavigate();

  const [summary, setSummary] = useState(null);
  const [pageData, setPageData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [searchInput, setSearchInput] = useState('');
  const [search, setSearch] = useState('');
  const [status, setStatus] = useState('ALL');
  const [page, setPage] = useState(0);
  const pageSize = 10;

  const loadData = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const [summaryRes, listRes] = await Promise.all([
        adminService.getOrganizationVerificationSummary(),
        adminService.getOrganizationVerifications({
          search,
          status,
          page,
          size: pageSize,
        }),
      ]);
      setSummary(summaryRes);
      setPageData(listRes);
    } catch (err) {
      setError(err.response?.data?.message || t('common.error', { defaultValue: 'Failed to load data.' }));
    } finally {
      setLoading(false);
    }
  }, [search, status, page, t]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  useEffect(() => {
    const timer = setTimeout(() => {
      setPage(0);
      setSearch(searchInput.trim());
    }, 300);
    return () => clearTimeout(timer);
  }, [searchInput]);

  const statusLabel = (value) => {
    switch (value) {
      case 'PENDING':
        return t('adminOrgVerification.status.pending', { defaultValue: 'Pending' });
      case 'APPROVED':
        return t('adminOrgVerification.status.approved', { defaultValue: 'Approved' });
      case 'REJECTED':
        return t('adminOrgVerification.status.rejected', { defaultValue: 'Rejected' });
      default:
        return t('adminOrgVerification.filters.all', { defaultValue: 'All' });
    }
  };

  const rows = pageData?.content || [];
  const totalPages = pageData?.totalPages ?? 0;
  const totalElements = pageData?.totalElements ?? 0;

  return (
    <div className="space-y-6 animate-fade-in pb-12">
      {/* Page Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 bg-white p-6 rounded-2xl border border-slate-200/80 shadow-sm">
        <div>
          <div className="inline-flex items-center gap-2 px-2.5 py-1 rounded-full bg-emerald-50 text-emerald-800 border border-emerald-200 text-xs font-semibold mb-2">
            <FileCheck2 className="w-3.5 h-3.5 text-emerald-600" />
            <span>{t('nav.organizationVerification', { defaultValue: 'Organization Verification' })}</span>
          </div>
          <h1 className="text-2xl font-bold text-slate-900">
            {t('adminOrgVerification.title', { defaultValue: 'Organization Verification' })}
          </h1>
          <p className="text-sm text-slate-500 mt-1">
            {t('adminOrgVerification.subtitle', {
              defaultValue: 'Review organization registrations, inspect submitted legal documents, and approve or reject onboarding requests.',
            })}
          </p>
        </div>

        <Button type="button" variant="outline" onClick={loadData} disabled={loading}>
          <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
          <span>{t('common.refresh', { defaultValue: 'Refresh' })}</span>
        </Button>
      </div>

      {error && (
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-sm flex items-center gap-2.5">
          <AlertCircle className="w-5 h-5 flex-shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Summary Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <Card className="p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-bold uppercase tracking-wider text-slate-500">
              {t('adminOrgVerification.summary.total', { defaultValue: 'Total Applications' })}
            </span>
            <div className="w-9 h-9 rounded-xl bg-slate-100 text-slate-700 flex items-center justify-center">
              <Building2 className="w-4 h-4" />
            </div>
          </div>
          <p className="text-3xl font-extrabold text-slate-900 mt-3">
            {summary?.totalApplications ?? 0}
          </p>
        </Card>

        <Card className="p-5 border-amber-200/80">
          <div className="flex items-center justify-between">
            <span className="text-xs font-bold uppercase tracking-wider text-amber-700">
              {t('adminOrgVerification.summary.pending', { defaultValue: 'Pending Applications' })}
            </span>
            <div className="w-9 h-9 rounded-xl bg-amber-50 text-amber-700 flex items-center justify-center">
              <Clock className="w-4 h-4" />
            </div>
          </div>
          <p className="text-3xl font-extrabold text-amber-800 mt-3">
            {summary?.pendingApplications ?? 0}
          </p>
        </Card>

        <Card className="p-5 border-emerald-200/80">
          <div className="flex items-center justify-between">
            <span className="text-xs font-bold uppercase tracking-wider text-emerald-700">
              {t('adminOrgVerification.summary.approved', { defaultValue: 'Approved Organizations' })}
            </span>
            <div className="w-9 h-9 rounded-xl bg-emerald-50 text-emerald-700 flex items-center justify-center">
              <CheckCircle2 className="w-4 h-4" />
            </div>
          </div>
          <p className="text-3xl font-extrabold text-emerald-800 mt-3">
            {summary?.approvedOrganizations ?? 0}
          </p>
        </Card>

        <Card className="p-5 border-rose-200/80">
          <div className="flex items-center justify-between">
            <span className="text-xs font-bold uppercase tracking-wider text-rose-700">
              {t('adminOrgVerification.summary.rejected', { defaultValue: 'Rejected Applications' })}
            </span>
            <div className="w-9 h-9 rounded-xl bg-rose-50 text-rose-700 flex items-center justify-center">
              <XCircle className="w-4 h-4" />
            </div>
          </div>
          <p className="text-3xl font-extrabold text-rose-800 mt-3">
            {summary?.rejectedApplications ?? 0}
          </p>
        </Card>
      </div>

      {/* Filters & Search */}
      <Card className="p-5 space-y-4">
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
          <div className="inline-flex flex-wrap p-1 rounded-xl bg-slate-100 border border-slate-200/80">
            {STATUS_TABS.map((tab) => {
              const active = status === tab;
              return (
                <button
                  key={tab}
                  type="button"
                  onClick={() => {
                    setStatus(tab);
                    setPage(0);
                  }}
                  className={`px-3.5 py-1.5 rounded-lg text-xs font-bold transition-all ${
                    active
                      ? 'bg-emerald-600 text-white shadow-sm'
                      : 'text-slate-600 hover:text-emerald-800 hover:bg-white/60'
                  }`}
                >
                  {statusLabel(tab)}
                </button>
              );
            })}
          </div>

          <div className="relative w-full lg:w-80">
            <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={searchInput}
              onChange={(e) => setSearchInput(e.target.value)}
              placeholder={t('adminOrgVerification.searchPlaceholder', {
                defaultValue: 'Search by organization, email, contact, or industry...',
              })}
              className="w-full pl-9 pr-3.5 py-2 bg-white border border-slate-300 rounded-xl text-sm text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500"
            />
          </div>
        </div>

        {/* Table */}
        <div className="overflow-x-auto rounded-xl border border-slate-200">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="bg-slate-50 border-b border-slate-200 text-[11px] font-bold uppercase tracking-wider text-slate-500">
                <th className="py-3.5 px-4">{t('adminOrgVerification.table.organizationName', { defaultValue: 'Organization Name' })}</th>
                <th className="py-3.5 px-4">{t('adminOrgVerification.table.organizationEmail', { defaultValue: 'Organization Email' })}</th>
                <th className="py-3.5 px-4">{t('adminOrgVerification.table.contactPerson', { defaultValue: 'Contact Person' })}</th>
                <th className="py-3.5 px-4">{t('adminOrgVerification.table.mobileNumber', { defaultValue: 'Mobile Number' })}</th>
                <th className="py-3.5 px-4">{t('adminOrgVerification.table.industry', { defaultValue: 'Industry' })}</th>
                <th className="py-3.5 px-4">{t('adminOrgVerification.table.submittedDate', { defaultValue: 'Submitted Date' })}</th>
                <th className="py-3.5 px-4">{t('adminOrgVerification.table.status', { defaultValue: 'Verification Status' })}</th>
                <th className="py-3.5 px-4 text-right">{t('adminOrgVerification.table.action', { defaultValue: 'Action' })}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 text-sm">
              {loading && rows.length === 0 ? (
                <tr>
                  <td colSpan={8} className="py-10 text-center text-slate-500">
                    {t('common.loading', { defaultValue: 'Loading...' })}
                  </td>
                </tr>
              ) : rows.length === 0 ? (
                <tr>
                  <td colSpan={8} className="py-10 text-center text-slate-500">
                    {t('adminOrgVerification.empty', {
                      defaultValue: 'No organization verification applications match your criteria.',
                    })}
                  </td>
                </tr>
              ) : (
                rows.map((item) => (
                  <tr
                    key={item.id}
                    onClick={() => navigate(`/admin/organization-verification/${item.id}`)}
                    className="hover:bg-emerald-50/40 cursor-pointer transition-colors"
                  >
                    <td className="py-3.5 px-4 font-semibold text-slate-900">
                      <div>{item.legalOrganizationName || item.organizationName}</div>
                      {item.legalOrganizationName &&
                        item.organizationName &&
                        item.legalOrganizationName !== item.organizationName && (
                          <div className="text-xs text-slate-500 font-normal">{item.organizationName}</div>
                        )}
                    </td>
                    <td className="py-3.5 px-4 text-slate-700">{item.email}</td>
                    <td className="py-3.5 px-4 text-slate-700">{item.contactPersonName || '-'}</td>
                    <td className="py-3.5 px-4 text-slate-700">{item.contactPhone || '-'}</td>
                    <td className="py-3.5 px-4 text-slate-700">{item.industry || '-'}</td>
                    <td className="py-3.5 px-4 text-slate-600 text-xs whitespace-nowrap">
                      {item.submittedAt ? formatDate(item.submittedAt) : '-'}
                    </td>
                    <td className="py-3.5 px-4">
                      <span
                        className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-bold border ${statusBadgeClass(
                          item.verificationStatus
                        )}`}
                      >
                        {statusLabel(item.verificationStatus)}
                      </span>
                    </td>
                    <td className="py-3.5 px-4 text-right">
                      <Button
                        type="button"
                        size="sm"
                        variant="outline"
                        onClick={(e) => {
                          e.stopPropagation();
                          navigate(`/admin/organization-verification/${item.id}`);
                        }}
                      >
                        <Eye className="w-3.5 h-3.5" />
                        <span>{t('adminOrgVerification.table.review', { defaultValue: 'Review' })}</span>
                      </Button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {/* Pagination */}
        {totalPages > 1 && (
          <div className="flex items-center justify-between pt-2 text-xs text-slate-600">
            <span>
              {t('adminOrgVerification.pagination', {
                current: page + 1,
                total: totalPages,
                count: totalElements,
                defaultValue: `Page ${page + 1} of ${totalPages} (${totalElements} applications)`,
              })}
            </span>
            <div className="flex items-center gap-2">
              <Button
                type="button"
                size="sm"
                variant="outline"
                disabled={page === 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
              >
                <ChevronLeft className="w-4 h-4" />
              </Button>
              <Button
                type="button"
                size="sm"
                variant="outline"
                disabled={page + 1 >= totalPages}
                onClick={() => setPage((p) => p + 1)}
              >
                <ChevronRight className="w-4 h-4" />
              </Button>
            </div>
          </div>
        )}
      </Card>
    </div>
  );
};

export default AdminOrganizationVerificationPage;
