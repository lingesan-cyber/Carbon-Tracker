import React, { useState, useEffect, useCallback } from 'react';
import { useTranslation } from 'react-i18next';
import {
  Headphones,
  Search,
  RefreshCw,
  CheckCircle2,
  Clock,
  AlertTriangle,
  Inbox,
  Send,
  Paperclip,
  Download,
  User as UserIcon,
  Mail,
  History,
  MessageSquare,
  XCircle,
  Loader2,
  ChevronLeft,
  ChevronRight,
  Eye,
} from 'lucide-react';
import StatCard from '../../components/common/StatCard';
import Modal from '../../components/common/Modal';
import Button from '../../components/common/Button';
import { useNotification } from '../../context/NotificationContext';
import supportService from '../../services/supportService';

const FILTER_OPTIONS = [
  { key: 'ALL', status: null, priority: null, labelKey: 'adminSupport.filters.all' },
  { key: 'OPEN', status: 'OPEN', priority: null, labelKey: 'adminSupport.filters.open' },
  { key: 'IN_PROGRESS', status: 'IN_PROGRESS', priority: null, labelKey: 'adminSupport.filters.inProgress' },
  { key: 'RESOLVED', status: 'RESOLVED', priority: null, labelKey: 'adminSupport.filters.resolved' },
  { key: 'CLOSED', status: 'CLOSED', priority: null, labelKey: 'adminSupport.filters.closed' },
  { key: 'HIGH_PRIORITY', status: null, priority: 'HIGH', labelKey: 'adminSupport.filters.highPriority' },
];

const getStatusBadgeClasses = (status) => {
  switch (status) {
    case 'OPEN':
      return 'bg-emerald-50 text-emerald-700 border-emerald-200';
    case 'IN_PROGRESS':
      return 'bg-emerald-900/10 text-emerald-950 border-emerald-700/30';
    case 'RESOLVED':
      return 'bg-emerald-600 text-white border-emerald-600';
    case 'CLOSED':
      return 'bg-slate-100 text-slate-600 border-slate-200';
    default:
      return 'bg-slate-100 text-slate-700 border-slate-200';
  }
};

const getPriorityBadgeClasses = (priority) => {
  switch (priority) {
    case 'HIGH':
      return 'bg-emerald-950 text-emerald-100 border-emerald-800';
    case 'MEDIUM':
      return 'bg-emerald-50 text-emerald-800 border-emerald-200';
    case 'LOW':
    default:
      return 'bg-slate-100 text-slate-700 border-slate-200';
  }
};

const formatDateTime = (isoString, locale) => {
  if (!isoString) return '-';
  try {
    return new Intl.DateTimeFormat(locale || 'en', {
      year: 'numeric',
      month: 'short',
      day: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(isoString));
  } catch {
    return isoString;
  }
};

const AdminSupportCenterPage = () => {
  const { t, i18n } = useTranslation();
  const { showNotification } = useNotification();

  // Statistics
  const [stats, setStats] = useState({
    totalTickets: 0,
    openTickets: 0,
    inProgressTickets: 0,
    resolvedTickets: 0,
    closedTickets: 0,
    highPriorityTickets: 0,
  });

  // Table & filter state
  const [activeFilter, setActiveFilter] = useState('ALL');
  const [searchQuery, setSearchQuery] = useState('');
  const [pageData, setPageData] = useState({
    content: [],
    totalPages: 0,
    totalElements: 0,
    number: 0,
  });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Selected Ticket Detail Modal
  const [selectedTicket, setSelectedTicket] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');

  // Admin Action Controls inside modal
  const [replyText, setReplyText] = useState('');
  const [resolutionText, setResolutionText] = useState('');
  const [actionLoading, setActionLoading] = useState(false);

  const loadStatistics = useCallback(async () => {
    try {
      const res = await supportService.getAdminStatistics();
      setStats(res);
    } catch {
      // handled gracefully
    }
  }, []);

  const loadTickets = useCallback(
    async (page = 0) => {
      try {
        setLoading(true);
        setError('');
        const filterObj = FILTER_OPTIONS.find((f) => f.key === activeFilter) || FILTER_OPTIONS[0];
        const res = await supportService.getAdminTickets({
          status: filterObj.status,
          priority: filterObj.priority,
          search: searchQuery,
          page,
          size: 12,
        });
        setPageData(res);
      } catch (err) {
        setError(err.response?.data?.message || t('adminSupport.errors.loadFailed'));
      } finally {
        setLoading(false);
      }
    },
    [activeFilter, searchQuery, t]
  );

  useEffect(() => {
    loadStatistics();
    loadTickets(0);
  }, [loadStatistics, loadTickets]);

  const refreshAll = async (page = pageData.number) => {
    await Promise.all([loadStatistics(), loadTickets(page)]);
  };

  const openTicketModal = async (ticketId) => {
    try {
      setDetailLoading(true);
      setDetailError('');
      setReplyText('');
      setResolutionText('');
      setSelectedTicket({ id: ticketId, loading: true });
      const detail = await supportService.getAdminTicketDetail(ticketId);
      setSelectedTicket(detail);
      setResolutionText(detail.resolutionMessage || '');
    } catch (err) {
      setDetailError(err.response?.data?.message || t('adminSupport.errors.detailFailed'));
    } finally {
      setDetailLoading(false);
    }
  };

  const handleSendAdminReply = async (e) => {
    e.preventDefault();
    if (!selectedTicket || actionLoading) return;
    if (!replyText.trim()) {
      showNotification(t('adminSupport.validation.replyRequired'), 'error');
      return;
    }

    try {
      setActionLoading(true);
      const updated = await supportService.addAdminReply(selectedTicket.id, {
        message: replyText,
        markInProgress: selectedTicket.status === 'OPEN',
      });
      setSelectedTicket(updated);
      setReplyText('');
      showNotification(t('adminSupport.messages.replySuccess'), 'success');
      await refreshAll();
    } catch (err) {
      showNotification(err.response?.data?.message || t('adminSupport.errors.actionFailed'), 'error');
    } finally {
      setActionLoading(false);
    }
  };

  const handleStatusChange = async (newStatus) => {
    if (!selectedTicket || actionLoading) return;

    try {
      setActionLoading(true);
      const updated = await supportService.updateAdminTicketStatus(selectedTicket.id, {
        status: newStatus,
        resolutionMessage: newStatus === 'RESOLVED' ? resolutionText : undefined,
      });
      setSelectedTicket(updated);
      if (newStatus === 'RESOLVED') {
        showNotification(t('adminSupport.messages.resolvedSuccess'), 'success');
      } else {
        showNotification(t('adminSupport.messages.statusUpdated'), 'success');
      }
      await refreshAll();
    } catch (err) {
      showNotification(err.response?.data?.message || t('adminSupport.errors.actionFailed'), 'error');
    } finally {
      setActionLoading(false);
    }
  };

  const handleDownloadAttachment = async (ticket) => {
    try {
      await supportService.openAttachment(ticket.id, ticket.attachmentName, true);
    } catch {
      showNotification(t('support.errors.attachmentFailed'), 'error');
    }
  };

  return (
    <div className="space-y-7 pb-12 animate-fade-in">
      {/* Page Title */}
      <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-3">
        <div>
          <p className="text-xs font-bold uppercase tracking-wider text-emerald-700 flex items-center gap-1.5">
            <Headphones className="w-3.5 h-3.5" />
            {t('nav.administration')}
          </p>
          <h1 className="mt-1 text-2xl font-extrabold tracking-tight text-slate-900">
            {t('adminSupport.title')}
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            {t('adminSupport.subtitle')}
          </p>
        </div>
        <Button variant="outline" onClick={() => refreshAll()} icon={RefreshCw}>
          {t('admin.refreshData')}
        </Button>
      </div>

      {/* ================================================================ */}
      {/* A. SUMMARY CARDS                                                 */}
      {/* ================================================================ */}
      <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-5 gap-4">
        <StatCard
          title={t('adminSupport.stats.total')}
          value={stats.totalTickets ?? 0}
          unit=""
          icon={Inbox}
          highlight
        />
        <StatCard
          title={t('adminSupport.stats.open')}
          value={stats.openTickets ?? 0}
          unit=""
          icon={Clock}
          iconColor="emerald"
        />
        <StatCard
          title={t('adminSupport.stats.inProgress')}
          value={stats.inProgressTickets ?? 0}
          unit=""
          icon={Loader2}
          iconColor="forest"
        />
        <StatCard
          title={t('adminSupport.stats.resolved')}
          value={stats.resolvedTickets ?? 0}
          unit=""
          icon={CheckCircle2}
          iconColor="emerald"
        />
        <StatCard
          title={t('adminSupport.stats.highPriority')}
          value={stats.highPriorityTickets ?? 0}
          unit=""
          icon={AlertTriangle}
          iconColor="amber"
        />
      </div>

      {/* ================================================================ */}
      {/* B. ALL SUPPORT TICKETS                                           */}
      {/* ================================================================ */}
      <div className="bg-white rounded-2xl border border-slate-200/80 shadow-sm p-5 sm:p-6 space-y-5">
        {/* Filters & Search bar */}
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-4">
          <div className="flex flex-wrap gap-1.5 p-1 rounded-xl bg-slate-100 border border-slate-200/80">
            {FILTER_OPTIONS.map((opt) => (
              <button
                key={opt.key}
                type="button"
                onClick={() => setActiveFilter(opt.key)}
                className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                  activeFilter === opt.key
                    ? 'bg-emerald-600 text-white shadow-sm'
                    : 'text-slate-600 hover:text-emerald-800 hover:bg-white/60'
                }`}
              >
                {t(opt.labelKey)}
              </button>
            ))}
          </div>

          <div className="relative w-full lg:w-80">
            <Search className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 h-4 w-4 text-slate-400" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder={t('adminSupport.searchPlaceholder')}
              className="w-full rounded-xl border border-slate-200 bg-slate-50 pl-9 pr-9 py-2 text-xs sm:text-sm text-slate-900 placeholder-slate-400 focus:border-emerald-500 focus:bg-white focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
            />
            {searchQuery && (
              <button
                type="button"
                onClick={() => setSearchQuery('')}
                className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-700"
              >
                <XCircle className="h-4 w-4" />
              </button>
            )}
          </div>
        </div>

        {error && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800 flex items-center justify-between">
            <span>{error}</span>
            <Button size="sm" variant="outline" onClick={() => loadTickets(0)}>
              {t('common.refresh')}
            </Button>
          </div>
        )}

        {/* Tickets Table */}
        <div className="overflow-x-auto rounded-xl border border-slate-200/80">
          <table className="min-w-full divide-y divide-slate-200 text-left text-xs sm:text-sm">
            <thead className="bg-slate-50 text-[11px] font-bold uppercase tracking-wider text-slate-500">
              <tr>
                <th className="px-4 py-3.5">{t('adminSupport.table.ticketId')}</th>
                <th className="px-4 py-3.5">{t('adminSupport.table.user')}</th>
                <th className="px-4 py-3.5">{t('adminSupport.table.subject')}</th>
                <th className="px-4 py-3.5">{t('adminSupport.table.category')}</th>
                <th className="px-4 py-3.5">{t('adminSupport.table.priority')}</th>
                <th className="px-4 py-3.5">{t('adminSupport.table.submitted')}</th>
                <th className="px-4 py-3.5">{t('adminSupport.table.updated')}</th>
                <th className="px-4 py-3.5">{t('adminSupport.table.status')}</th>
                <th className="px-4 py-3.5 text-right">{t('adminSupport.table.action')}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100 bg-white">
              {loading ? (
                [...Array(5)].map((_, i) => (
                  <tr key={i}>
                    <td colSpan={9} className="px-4 py-4">
                      <div className="h-6 rounded bg-slate-100 animate-pulse" />
                    </td>
                  </tr>
                ))
              ) : (pageData.content || []).length === 0 ? (
                <tr>
                  <td colSpan={9} className="px-4 py-12 text-center text-slate-500">
                    {t('adminSupport.empty')}
                  </td>
                </tr>
              ) : (
                pageData.content.map((ticket) => (
                  <tr
                    key={ticket.id}
                    className="hover:bg-emerald-50/30 transition-colors"
                  >
                    <td className="px-4 py-3.5 whitespace-nowrap">
                      <span className="font-mono text-xs font-bold text-emerald-800 bg-emerald-50 border border-emerald-200 px-2 py-0.5 rounded-md">
                        {ticket.ticketNumber}
                      </span>
                    </td>
                    <td className="px-4 py-3.5">
                      <div className="font-semibold text-slate-900">{ticket.userName}</div>
                      <div className="text-[11px] text-slate-500">{ticket.userEmail}</div>
                    </td>
                    <td className="px-4 py-3.5 max-w-[220px]">
                      <div className="font-semibold text-slate-800 truncate">{ticket.subject}</div>
                    </td>
                    <td className="px-4 py-3.5 whitespace-nowrap text-xs text-slate-600">
                      {t(`support.categories.${ticket.category}`, ticket.categoryDisplayName)}
                    </td>
                    <td className="px-4 py-3.5 whitespace-nowrap">
                      <span
                        className={`text-[10px] font-bold uppercase tracking-wider px-2.5 py-0.5 rounded-full border ${getPriorityBadgeClasses(
                          ticket.priority
                        )}`}
                      >
                        {t(`support.priorities.${ticket.priority}`)}
                      </span>
                    </td>
                    <td className="px-4 py-3.5 whitespace-nowrap text-xs text-slate-500">
                      {formatDateTime(ticket.createdAt, i18n.language)}
                    </td>
                    <td className="px-4 py-3.5 whitespace-nowrap text-xs text-slate-500">
                      {formatDateTime(ticket.updatedAt, i18n.language)}
                    </td>
                    <td className="px-4 py-3.5 whitespace-nowrap">
                      <span
                        className={`text-[10px] font-bold uppercase tracking-wider px-2.5 py-0.5 rounded-full border ${getStatusBadgeClasses(
                          ticket.status
                        )}`}
                      >
                        {t(`support.statuses.${ticket.status}`)}
                      </span>
                    </td>
                    <td className="px-4 py-3.5 whitespace-nowrap text-right">
                      <button
                        type="button"
                        onClick={() => openTicketModal(ticket.id)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-1.5 text-xs font-semibold text-emerald-800 hover:bg-emerald-600 hover:text-white transition-colors"
                      >
                        <Eye className="h-3.5 w-3.5" />
                        {t('adminSupport.table.manage')}
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {/* Pagination */}
        {pageData.totalPages > 1 && (
          <div className="flex items-center justify-between pt-2 text-xs text-slate-600">
            <span>
              {t('adminSupport.pagination.showing', {
                current: pageData.number + 1,
                total: pageData.totalPages,
                count: pageData.totalElements,
              })}
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={pageData.number <= 0}
                onClick={() => loadTickets(pageData.number - 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-3 py-1.5 font-semibold hover:bg-slate-50 disabled:opacity-40"
              >
                <ChevronLeft className="h-3.5 w-3.5" />
                {t('adminSupport.pagination.prev')}
              </button>
              <button
                type="button"
                disabled={pageData.number + 1 >= pageData.totalPages}
                onClick={() => loadTickets(pageData.number + 1)}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-200 px-3 py-1.5 font-semibold hover:bg-slate-50 disabled:opacity-40"
              >
                {t('adminSupport.pagination.next')}
                <ChevronRight className="h-3.5 w-3.5" />
              </button>
            </div>
          </div>
        )}
      </div>

      {/* ================================================================ */}
      {/* C. ADMIN TICKET DETAILS & MANAGEMENT MODAL                       */}
      {/* ================================================================ */}
      <Modal
        isOpen={Boolean(selectedTicket)}
        onClose={() => setSelectedTicket(null)}
        title={
          selectedTicket?.ticketNumber
            ? `${selectedTicket.ticketNumber} — ${selectedTicket.subject}`
            : t('adminSupport.modal.title')
        }
        subtitle={
          selectedTicket?.category
            ? t(`support.categories.${selectedTicket.category}`)
            : ''
        }
        maxWidth="max-w-3xl"
      >
        {detailLoading ? (
          <div className="py-12 text-center text-sm text-slate-500">{t('common.loading')}</div>
        ) : detailError ? (
          <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-rose-800">
            {detailError}
          </div>
        ) : (
          selectedTicket && (
            <div className="space-y-5">
              {/* Complete User Info & Meta */}
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4 text-xs">
                <div className="space-y-1.5">
                  <div className="flex items-center gap-2 font-bold text-slate-900">
                    <UserIcon className="h-4 w-4 text-emerald-600" />
                    <span>{selectedTicket.userName}</span>
                    <span className="text-[11px] font-normal text-slate-400">
                      {t('adminSupport.modal.userIdBadge', { id: selectedTicket.userId })}
                    </span>
                  </div>
                  <div className="flex items-center gap-2 text-slate-600">
                    <Mail className="h-4 w-4 text-emerald-600" />
                    <span>{selectedTicket.userEmail}</span>
                  </div>
                </div>
                <div className="space-y-1.5 sm:text-right">
                  <div className="flex sm:justify-end items-center gap-2">
                    <span
                      className={`text-[10px] font-bold uppercase tracking-wider px-2.5 py-0.5 rounded-full border ${getPriorityBadgeClasses(
                        selectedTicket.priority
                      )}`}
                    >
                      {t(`support.priorities.${selectedTicket.priority}`)}
                    </span>
                    <span
                      className={`text-[10px] font-bold uppercase tracking-wider px-2.5 py-0.5 rounded-full border ${getStatusBadgeClasses(
                        selectedTicket.status
                      )}`}
                    >
                      {t(`support.statuses.${selectedTicket.status}`)}
                    </span>
                  </div>
                  <div className="text-[11px] text-slate-500">
                    {t('support.card.submitted')}: {formatDateTime(selectedTicket.createdAt, i18n.language)}
                  </div>
                </div>
              </div>

              {/* Description */}
              <div className="rounded-xl border border-slate-200 bg-white p-4 space-y-1.5">
                <p className="text-xs font-bold uppercase tracking-wider text-slate-500">
                  {t('support.form.description')}
                </p>
                <p className="text-sm text-slate-800 whitespace-pre-wrap leading-relaxed">
                  {selectedTicket.description}
                </p>
              </div>

              {/* Attachment */}
              {selectedTicket.hasAttachment && (
                <div className="flex items-center justify-between rounded-xl border border-emerald-200 bg-emerald-50/40 px-4 py-3">
                  <div className="flex items-center gap-2 text-xs font-medium text-slate-700">
                    <Paperclip className="h-4 w-4 text-emerald-600" />
                    <span>{selectedTicket.attachmentName}</span>
                  </div>
                  <button
                    type="button"
                    onClick={() => handleDownloadAttachment(selectedTicket)}
                    className="inline-flex items-center gap-1.5 text-xs font-bold text-emerald-700 hover:text-emerald-900"
                  >
                    <Download className="h-3.5 w-3.5" />
                    {t('support.detail.downloadAttachment')}
                  </button>
                </div>
              )}

              {/* Previous Conversation & Admin Responses */}
              <div className="space-y-2.5">
                <h4 className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                  <MessageSquare className="h-3.5 w-3.5 text-emerald-600" />
                  {t('support.detail.conversation')}
                </h4>
                {(selectedTicket.replies || []).length === 0 ? (
                  <p className="text-xs text-slate-400 italic">{t('support.detail.noRepliesYet')}</p>
                ) : (
                  <div className="space-y-2 max-h-48 overflow-y-auto pr-1">
                    {selectedTicket.replies.map((reply) => {
                      const isAdmin = reply.senderRole === 'ADMIN';
                      return (
                        <div
                          key={reply.id}
                          className={`rounded-xl border p-3 text-xs sm:text-sm ${
                            isAdmin
                              ? 'border-emerald-200 bg-emerald-50/60'
                              : 'border-slate-200 bg-white'
                          }`}
                        >
                          <div className="flex items-center justify-between gap-2 mb-1">
                            <span className="font-bold text-slate-900">
                              {reply.senderName}{' '}
                              <span
                                className={`ml-1 text-[10px] font-bold uppercase px-2 py-0.5 rounded-full ${
                                  isAdmin
                                    ? 'bg-emerald-600 text-white'
                                    : 'bg-slate-200 text-slate-700'
                                }`}
                              >
                                {t(`adminSupport.roles.${reply.senderRole}`, { defaultValue: reply.senderRole })}
                              </span>
                            </span>
                            <span className="text-[11px] text-slate-400">
                              {formatDateTime(reply.createdAt, i18n.language)}
                            </span>
                          </div>
                          <p className="text-slate-700 whitespace-pre-wrap">{reply.message}</p>
                        </div>
                      );
                    })}
                  </div>
                )}

                {/* Add Admin Response Form */}
                <form onSubmit={handleSendAdminReply} className="pt-2 space-y-2">
                  <label className="block text-xs font-semibold text-slate-600">
                    {t('adminSupport.modal.addResponse')}
                  </label>
                  <textarea
                    rows={2}
                    value={replyText}
                    onChange={(e) => setReplyText(e.target.value)}
                    placeholder={t('adminSupport.modal.responsePlaceholder')}
                    className="w-full rounded-xl border border-slate-200 px-3 py-2 text-xs sm:text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
                  />
                  <div className="flex justify-end">
                    <Button
                      type="submit"
                      size="sm"
                      variant="secondary"
                      loading={actionLoading}
                      disabled={actionLoading}
                      icon={Send}
                    >
                      {t('adminSupport.modal.sendResponse')}
                    </Button>
                  </div>
                </form>
              </div>

              {/* Resolution Message & Status Workflow Actions */}
              <div className="rounded-xl border border-emerald-200/80 bg-emerald-50/40 p-4 space-y-3">
                <div>
                  <label className="block text-xs font-bold uppercase tracking-wider text-emerald-900 mb-1.5">
                    {t('adminSupport.modal.resolutionMessageLabel')}
                  </label>
                  <textarea
                    rows={2}
                    value={resolutionText}
                    onChange={(e) => setResolutionText(e.target.value)}
                    placeholder={t('adminSupport.modal.resolutionPlaceholder')}
                    className="w-full rounded-xl border border-emerald-200 bg-white px-3 py-2 text-xs sm:text-sm text-slate-900 focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
                  />
                </div>

                <div className="flex flex-wrap items-center justify-end gap-2.5 pt-1">
                  {selectedTicket.status !== 'IN_PROGRESS' && (
                    <Button
                      type="button"
                      size="sm"
                      variant="outline"
                      disabled={actionLoading}
                      onClick={() => handleStatusChange('IN_PROGRESS')}
                    >
                      {t('adminSupport.actions.markInProgress')}
                    </Button>
                  )}
                  {selectedTicket.status !== 'CLOSED' && (
                    <Button
                      type="button"
                      size="sm"
                      variant="ghost"
                      disabled={actionLoading}
                      onClick={() => handleStatusChange('CLOSED')}
                    >
                      {t('adminSupport.actions.closeTicket')}
                    </Button>
                  )}
                  <Button
                    type="button"
                    size="sm"
                    variant="primary"
                    loading={actionLoading}
                    disabled={actionLoading}
                    icon={CheckCircle2}
                    onClick={() => handleStatusChange('RESOLVED')}
                  >
                    {t('adminSupport.actions.markResolved')}
                  </Button>
                </div>
              </div>

              {/* Previous Status Changes (History) */}
              {(selectedTicket.history || []).length > 0 && (
                <div className="space-y-2 border-t border-slate-100 pt-3">
                  <h4 className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <History className="h-3.5 w-3.5 text-emerald-600" />
                    {t('support.detail.history')}
                  </h4>
                  <div className="space-y-1.5 max-h-40 overflow-y-auto">
                    {selectedTicket.history.map((h) => (
                      <div
                        key={h.id}
                        className="flex items-start justify-between gap-3 rounded-lg bg-slate-50 px-3 py-2 text-xs border border-slate-100"
                      >
                        <div>
                          <span className="font-semibold text-slate-800">
                            {h.oldStatus ? `${t(`support.statuses.${h.oldStatus}`, h.oldStatus)} → ` : ''}
                            {t(`support.statuses.${h.newStatus}`, h.newStatus)}
                          </span>
                          <span className="text-slate-500"> ({h.changedByName})</span>
                          {h.note && <p className="text-slate-600 mt-0.5">{h.note}</p>}
                        </div>
                        <span className="text-[11px] text-slate-400 whitespace-nowrap">
                          {formatDateTime(h.createdAt, i18n.language)}
                        </span>
                      </div>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )
        )}
      </Modal>
    </div>
  );
};

export default AdminSupportCenterPage;
