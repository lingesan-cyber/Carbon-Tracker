import React, { useState, useEffect, useCallback, useMemo, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { useSearchParams } from 'react-router-dom';
import {
  LifeBuoy,
  Search,
  Send,
  Paperclip,
  X,
  CheckCircle2,
  AlertCircle,
  Clock,
  MessageSquare,
  FileText,
  Download,
  RefreshCw,
  History,
  Sparkles,
  ArrowRight,
  Eye,
  Activity,
} from 'lucide-react';
import Modal from '../components/common/Modal';
import Button from '../components/common/Button';
import { useNotification } from '../context/NotificationContext';
import supportService, {
  TICKET_CATEGORIES,
  TICKET_PRIORITIES,
  TICKET_STATUSES,
} from '../services/supportService';

const MAX_FILE_SIZE_BYTES = 5 * 1024 * 1024;
const ALLOWED_MIME_TYPES = new Set([
  'image/png',
  'image/jpeg',
  'image/jpg',
  'image/webp',
  'image/gif',
  'application/pdf',
  'text/plain',
]);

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

const SupportPage = () => {
  const { t, i18n } = useTranslation();
  const { showNotification } = useNotification();

  // Search state
  const [searchQuery, setSearchQuery] = useState('');

  // Form state
  const [subject, setSubject] = useState('');
  const [category, setCategory] = useState('TECHNICAL_ISSUE');
  const [priority, setPriority] = useState('MEDIUM');
  const [description, setDescription] = useState('');
  const [attachment, setAttachment] = useState(null);
  const [formErrors, setFormErrors] = useState({});
  const [submitError, setSubmitError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [submittedTicket, setSubmittedTicket] = useState(null);

  // My Tickets state (filtered for ticket history list)
  const [tickets, setTickets] = useState([]);
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [loadingTickets, setLoadingTickets] = useState(true);
  const [ticketsError, setTicketsError] = useState('');

  // Unfiltered tickets for My Support Overview counts & recent activity
  const [overviewTickets, setOverviewTickets] = useState([]);
  const [loadingOverview, setLoadingOverview] = useState(true);

  const ticketsSectionRef = useRef(null);

  // Ticket detail modal state
  const [selectedTicket, setSelectedTicket] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [replyMessage, setReplyMessage] = useState('');
  const [sendingReply, setSendingReply] = useState(false);
  const [replyError, setReplyError] = useState('');

  const [searchParams] = useSearchParams();
  const ticketParam = searchParams.get('ticket');
  const handledTicketParamRef = useRef(null);

  const loadMyTickets = useCallback(async () => {
    try {
      setLoadingTickets(true);
      setTicketsError('');
      const data = await supportService.getMyTickets({
        status: statusFilter,
        search: searchQuery,
      });
      setTickets(data);
    } catch (err) {
      setTicketsError(err.response?.data?.message || t('support.errors.loadFailed'));
    } finally {
      setLoadingTickets(false);
    }
  }, [statusFilter, searchQuery, t]);

  const loadOverviewTickets = useCallback(async () => {
    try {
      setLoadingOverview(true);
      const data = await supportService.getMyTickets({ status: 'ALL', search: '' });
      setOverviewTickets(Array.isArray(data) ? data : []);
    } catch {
      // Non-blocking overview fetch; history section shows error if backend is unreachable
    } finally {
      setLoadingOverview(false);
    }
  }, []);

  useEffect(() => {
    loadMyTickets();
  }, [loadMyTickets]);

  useEffect(() => {
    loadOverviewTickets();
  }, [loadOverviewTickets]);

  useEffect(() => {
    if (loadingTickets || !ticketParam || handledTicketParamRef.current === ticketParam) {
      return;
    }
    handledTicketParamRef.current = ticketParam;
    const target = ticketParam.trim().toUpperCase();
    const matched = (tickets || []).find(
      (tk) =>
        tk.ticketNumber?.toUpperCase() === target ||
        String(tk.id) === ticketParam.trim()
    );
    if (matched) {
      openTicketDetails(matched.id);
    } else {
      showNotification(t('support.errors.detailFailed'), 'error');
    }
  }, [loadingTickets, ticketParam, tickets, showNotification, t]);

  const ticketCounts = useMemo(() => {
    let open = 0;
    let inProgress = 0;
    let resolved = 0;
    for (const tk of overviewTickets) {
      if (tk.status === 'OPEN') open++;
      else if (tk.status === 'IN_PROGRESS') inProgress++;
      else if (tk.status === 'RESOLVED') resolved++;
    }
    return { open, inProgress, resolved };
  }, [overviewTickets]);

  const recentOverviewTickets = useMemo(() => {
    return [...overviewTickets]
      .sort((a, b) => {
        const aTime = new Date(a.updatedAt || a.createdAt || 0).getTime();
        const bTime = new Date(b.updatedAt || b.createdAt || 0).getTime();
        return bTime - aTime;
      })
      .slice(0, 3);
  }, [overviewTickets]);

  const scrollToTickets = (nextStatus = 'ALL') => {
    setStatusFilter(nextStatus);
    if (nextStatus === 'ALL' && searchQuery) {
      setSearchQuery('');
    }
    setTimeout(() => {
      ticketsSectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    }, 40);
  };

  const handleFileChange = (e) => {
    const file = e.target.files?.[0];
    if (!file) return;

    if (file.size > MAX_FILE_SIZE_BYTES) {
      setFormErrors((prev) => ({
        ...prev,
        attachment: t('support.validation.fileTooLarge'),
      }));
      e.target.value = '';
      return;
    }

    if (!ALLOWED_MIME_TYPES.has(file.type.toLowerCase())) {
      setFormErrors((prev) => ({
        ...prev,
        attachment: t('support.validation.invalidFileType'),
      }));
      e.target.value = '';
      return;
    }

    setFormErrors((prev) => ({ ...prev, attachment: undefined }));
    setAttachment(file);
  };

  const validateForm = () => {
    const errors = {};
    if (!subject.trim()) {
      errors.subject = t('support.validation.subjectRequired');
    } else if (subject.trim().length > 200) {
      errors.subject = t('support.validation.subjectMax');
    }

    if (!category) {
      errors.category = t('support.validation.categoryRequired');
    }

    if (!description.trim()) {
      errors.description = t('support.validation.descriptionRequired');
    } else if (description.trim().length > 5000) {
      errors.description = t('support.validation.descriptionMax');
    }

    setFormErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitting) return;
    if (!validateForm()) return;

    try {
      setSubmitting(true);
      setSubmitError('');
      const created = await supportService.createTicket({
        subject,
        category,
        priority,
        description,
        attachment,
      });

      setSubmittedTicket(created);
      setSubject('');
      setCategory('TECHNICAL_ISSUE');
      setPriority('MEDIUM');
      setDescription('');
      setAttachment(null);
      setFormErrors({});
      showNotification(t('support.messages.submitSuccess'), 'success');
      await Promise.all([loadMyTickets(), loadOverviewTickets()]);
    } catch (err) {
      const msg = err.response?.data?.message || t('support.errors.submitFailed');
      setSubmitError(msg);
      showNotification(msg, 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const openTicketDetails = async (ticketId) => {
    try {
      setDetailLoading(true);
      setDetailError('');
      setReplyMessage('');
      setReplyError('');
      setSelectedTicket({ id: ticketId, loading: true });
      const detail = await supportService.getMyTicketDetail(ticketId);
      setSelectedTicket(detail);
    } catch (err) {
      setDetailError(err.response?.data?.message || t('support.errors.detailFailed'));
    } finally {
      setDetailLoading(false);
    }
  };

  const handleSendReply = async (e) => {
    e.preventDefault();
    if (!selectedTicket || sendingReply) return;
    if (!replyMessage.trim()) {
      setReplyError(t('support.validation.replyRequired'));
      return;
    }

    try {
      setSendingReply(true);
      setReplyError('');
      const updated = await supportService.addUserReply(selectedTicket.id, replyMessage);
      setSelectedTicket(updated);
      setReplyMessage('');
      showNotification(t('support.messages.replySuccess'), 'success');
      await Promise.all([loadMyTickets(), loadOverviewTickets()]);
    } catch (err) {
      setReplyError(err.response?.data?.message || t('support.errors.replyFailed'));
    } finally {
      setSendingReply(false);
    }
  };

  const handleDownloadAttachment = async (ticket) => {
    try {
      await supportService.openAttachment(ticket.id, ticket.attachmentName, false);
    } catch {
      showNotification(t('support.errors.attachmentFailed'), 'error');
    }
  };

  return (
    <div className="space-y-7 pb-12 animate-fade-in">
      {/* ================================================================ */}
      {/* A. SUPPORT PAGE HEADER                                           */}
      {/* ================================================================ */}
      <div className="relative overflow-hidden rounded-2xl border border-emerald-900/80 bg-gradient-to-br from-forest-950 via-emerald-950 to-forest-900 p-6 sm:p-8 text-white shadow-card">
        <div className="absolute -right-10 -top-10 h-44 w-44 rounded-full bg-emerald-500/15 blur-2xl pointer-events-none" />
        <div className="relative z-10 max-w-3xl space-y-4">
          <div className="inline-flex items-center gap-2 rounded-full border border-emerald-500/30 bg-emerald-900/50 px-3 py-1 text-xs font-semibold text-emerald-300">
            <LifeBuoy className="h-3.5 w-3.5 text-emerald-400" />
            <span>{t('nav.support')}</span>
          </div>
          <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-white">
            {t('support.heroTitle')}
          </h1>
          <p className="text-sm sm:text-base text-emerald-100/80">
            {t('support.heroSubtitle')}
          </p>

          {/* Search input */}
          <div className="relative pt-1 max-w-xl">
            <Search className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 h-4 w-4 text-emerald-300/80 mt-0.5" />
            <input
              type="text"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder={t('support.searchPlaceholder')}
              className="w-full rounded-xl border border-emerald-700/70 bg-emerald-950/70 pl-10 pr-10 py-3 text-sm text-white placeholder-emerald-200/50 focus:border-emerald-400 focus:outline-none focus:ring-2 focus:ring-emerald-400/30 transition-all"
            />
            {searchQuery && (
              <button
                type="button"
                onClick={() => setSearchQuery('')}
                className="absolute right-3 top-1/2 -translate-y-1/2 mt-0.5 text-emerald-300 hover:text-white"
                aria-label={t('common.cancel')}
              >
                <X className="h-4 w-4" />
              </button>
            )}
          </div>
        </div>
      </div>

      {/* ================================================================ */}
      {/* B. CREATE TICKET & MY SUPPORT OVERVIEW GRID                      */}
      {/* ================================================================ */}
      <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
        {/* Create Support Ticket Form */}
        <div className="lg:col-span-7 bg-white rounded-2xl border border-slate-200/80 shadow-sm p-6 sm:p-7 flex flex-col">
          <div className="flex items-center gap-3 mb-5 pb-4 border-b border-slate-100">
            <div className="w-10 h-10 rounded-xl bg-emerald-50 border border-emerald-100 flex items-center justify-center text-emerald-700">
              <MessageSquare className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-lg font-bold text-slate-900">
                {t('support.form.title')}
              </h2>
              <p className="text-xs text-slate-500">
                {t('support.form.subtitle')}
              </p>
            </div>
          </div>

          {submittedTicket && (
            <div className="mb-5 rounded-xl border border-emerald-200 bg-emerald-50/90 p-4 flex items-start justify-between gap-3 animate-fade-in">
              <div className="flex items-start gap-3">
                <CheckCircle2 className="h-5 w-5 text-emerald-600 flex-shrink-0 mt-0.5" />
                <div className="text-xs sm:text-sm text-emerald-950">
                  <p className="font-bold">{t('support.messages.submitSuccess')}</p>
                  <p className="mt-1 text-emerald-800">
                    {t('support.messages.generatedTicketId')}:{' '}
                    <span className="font-mono font-bold bg-white px-2 py-0.5 rounded border border-emerald-200">
                      {submittedTicket.ticketNumber}
                    </span>
                  </p>
                </div>
              </div>
              <button
                type="button"
                onClick={() => setSubmittedTicket(null)}
                className="text-emerald-700 hover:text-emerald-900"
              >
                <X className="h-4 w-4" />
              </button>
            </div>
          )}

          {submitError && (
            <div className="mb-5 rounded-xl border border-rose-200 bg-rose-50 p-3.5 flex items-center gap-2.5 text-xs sm:text-sm text-rose-800">
              <AlertCircle className="h-4 w-4 text-rose-600 flex-shrink-0" />
              <span>{submitError}</span>
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-4" noValidate>
            {/* Subject */}
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-600 mb-1.5">
                {t('support.form.subject')} <span className="text-rose-500">*</span>
              </label>
              <input
                type="text"
                value={subject}
                onChange={(e) => {
                  setSubject(e.target.value);
                  if (formErrors.subject) setFormErrors((p) => ({ ...p, subject: undefined }));
                }}
                maxLength={200}
                placeholder={t('support.form.subjectPlaceholder')}
                className={`w-full rounded-xl border px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 focus:outline-none focus:ring-2 transition-all ${
                  formErrors.subject
                    ? 'border-rose-300 focus:border-rose-500 focus:ring-rose-200'
                    : 'border-slate-200 focus:border-emerald-500 focus:ring-emerald-500/20'
                }`}
              />
              {formErrors.subject && (
                <p className="mt-1 text-xs font-medium text-rose-600">{formErrors.subject}</p>
              )}
            </div>

            {/* Category & Priority row */}
            <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
              <div>
                <label className="block text-xs font-semibold uppercase tracking-wider text-slate-600 mb-1.5">
                  {t('support.form.category')}
                </label>
                <select
                  value={category}
                  onChange={(e) => setCategory(e.target.value)}
                  className="w-full rounded-xl border border-slate-200 bg-white px-3.5 py-2.5 text-sm text-slate-900 focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
                >
                  {TICKET_CATEGORIES.map((cat) => (
                    <option key={cat} value={cat}>
                      {t(`support.categories.${cat}`)}
                    </option>
                  ))}
                </select>
              </div>

              <div>
                <label className="block text-xs font-semibold uppercase tracking-wider text-slate-600 mb-1.5">
                  {t('support.form.priority')}
                </label>
                <div className="grid grid-cols-3 gap-2">
                  {TICKET_PRIORITIES.map((p) => {
                    const active = priority === p;
                    return (
                      <button
                        key={p}
                        type="button"
                        onClick={() => setPriority(p)}
                        className={`rounded-xl border px-2.5 py-2.5 text-xs font-semibold transition-all ${
                          active
                            ? 'border-emerald-600 bg-emerald-600 text-white shadow-sm'
                            : 'border-slate-200 bg-slate-50 text-slate-600 hover:bg-emerald-50 hover:text-emerald-800'
                        }`}
                      >
                        {t(`support.priorities.${p}`)}
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>

            {/* Description */}
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-600 mb-1.5">
                {t('support.form.description')} <span className="text-rose-500">*</span>
              </label>
              <textarea
                rows={4}
                value={description}
                onChange={(e) => {
                  setDescription(e.target.value);
                  if (formErrors.description) setFormErrors((p) => ({ ...p, description: undefined }));
                }}
                maxLength={5000}
                placeholder={t('support.form.descriptionPlaceholder')}
                className={`w-full rounded-xl border px-3.5 py-2.5 text-sm text-slate-900 placeholder-slate-400 focus:outline-none focus:ring-2 transition-all resize-y ${
                  formErrors.description
                    ? 'border-rose-300 focus:border-rose-500 focus:ring-rose-200'
                    : 'border-slate-200 focus:border-emerald-500 focus:ring-emerald-500/20'
                }`}
              />
              <div className="mt-1 flex items-center justify-between text-[11px] text-slate-400">
                <span className="text-rose-600 font-medium">{formErrors.description || ''}</span>
                <span>{description.length}/5000</span>
              </div>
            </div>

            {/* Optional Attachment */}
            <div>
              <label className="block text-xs font-semibold uppercase tracking-wider text-slate-600 mb-1.5">
                {t('support.form.attachment')}
              </label>
              <div className="flex flex-wrap items-center gap-3">
                <label className="inline-flex cursor-pointer items-center gap-2 rounded-xl border border-dashed border-emerald-300 bg-emerald-50/50 px-4 py-2.5 text-xs font-semibold text-emerald-800 hover:bg-emerald-50 transition-colors">
                  <Paperclip className="h-4 w-4 text-emerald-600" />
                  <span>{t('support.form.chooseFile')}</span>
                  <input
                    type="file"
                    accept="image/png,image/jpeg,image/webp,image/gif,application/pdf,text/plain"
                    onChange={handleFileChange}
                    className="hidden"
                  />
                </label>

                {attachment ? (
                  <div className="inline-flex items-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-700">
                    <FileText className="h-3.5 w-3.5 text-emerald-600" />
                    <span className="max-w-[180px] truncate font-medium">{attachment.name}</span>
                    <button
                      type="button"
                      onClick={() => setAttachment(null)}
                      className="text-slate-400 hover:text-rose-600"
                    >
                      <X className="h-3.5 w-3.5" />
                    </button>
                  </div>
                ) : (
                  <span className="text-[11px] text-slate-400">
                    {t('support.form.attachmentHint')}
                  </span>
                )}
              </div>
              {formErrors.attachment && (
                <p className="mt-1 text-xs font-medium text-rose-600">{formErrors.attachment}</p>
              )}
            </div>

            {/* Submit button */}
            <div className="pt-2 flex justify-end">
              <Button type="submit" loading={submitting} disabled={submitting} icon={Send}>
                {t('support.form.submit')}
              </Button>
            </div>
          </form>
        </div>

        {/* My Support Overview Dashboard */}
        <div className="lg:col-span-5 bg-white rounded-2xl border border-slate-200/80 shadow-sm p-6 sm:p-7 flex flex-col gap-5">
          {/* Header */}
          <div className="flex items-center justify-between gap-3 pb-3.5 border-b border-slate-100">
            <div className="flex items-center gap-3 min-w-0">
              <div className="w-10 h-10 rounded-xl bg-emerald-50 border border-emerald-100 flex items-center justify-center text-emerald-700 flex-shrink-0">
                <Activity className="w-5 h-5" />
              </div>
              <div className="min-w-0">
                <h2 className="text-lg font-bold text-slate-900 truncate">
                  {t('support.overview.title', { defaultValue: 'My Support Overview' })}
                </h2>
                <p className="text-xs text-slate-500">
                  {t('support.overview.subtitle', { defaultValue: 'Real-time summary of your support requests' })}
                </p>
              </div>
            </div>

            <button
              type="button"
              onClick={loadOverviewTickets}
              disabled={loadingOverview}
              className="p-2 rounded-xl border border-slate-200 bg-white text-emerald-700 hover:bg-emerald-50 transition-colors flex-shrink-0"
              title={t('common.refresh')}
            >
              <RefreshCw className={`h-3.5 w-3.5 ${loadingOverview ? 'animate-spin' : ''}`} />
            </button>
          </div>

          {/* Ticket Summary Cards */}
          <div className="grid grid-cols-3 gap-2.5">
            <button
              type="button"
              onClick={() => scrollToTickets('OPEN')}
              className="p-3 rounded-xl bg-emerald-50/70 hover:bg-emerald-50 border border-emerald-200/80 text-left transition-all"
            >
              <div className="flex items-center justify-between gap-1 text-emerald-700">
                <Clock className="w-4 h-4" />
                <span className="text-xl font-extrabold text-slate-900 leading-none">
                  {loadingOverview ? '—' : ticketCounts.open}
                </span>
              </div>
              <p className="text-[11px] font-semibold text-emerald-800 mt-1.5 truncate">
                {t('support.statuses.OPEN', { defaultValue: 'Open' })}
              </p>
            </button>

            <button
              type="button"
              onClick={() => scrollToTickets('IN_PROGRESS')}
              className="p-3 rounded-xl bg-slate-50 hover:bg-emerald-50/40 border border-emerald-700/25 text-left transition-all"
            >
              <div className="flex items-center justify-between gap-1 text-emerald-900">
                <RefreshCw className="w-4 h-4" />
                <span className="text-xl font-extrabold text-slate-900 leading-none">
                  {loadingOverview ? '—' : ticketCounts.inProgress}
                </span>
              </div>
              <p className="text-[11px] font-semibold text-slate-700 mt-1.5 truncate">
                {t('support.statuses.IN_PROGRESS', { defaultValue: 'In Progress' })}
              </p>
            </button>

            <button
              type="button"
              onClick={() => scrollToTickets('RESOLVED')}
              className="p-3 rounded-xl bg-emerald-600/10 hover:bg-emerald-600/15 border border-emerald-600/30 text-left transition-all"
            >
              <div className="flex items-center justify-between gap-1 text-emerald-700">
                <CheckCircle2 className="w-4 h-4" />
                <span className="text-xl font-extrabold text-slate-900 leading-none">
                  {loadingOverview ? '—' : ticketCounts.resolved}
                </span>
              </div>
              <p className="text-[11px] font-semibold text-emerald-800 mt-1.5 truncate">
                {t('support.statuses.RESOLVED', { defaultValue: 'Resolved' })}
              </p>
            </button>
          </div>

          {/* Recent Support Activity (Latest 3 Tickets) */}
          <div className="space-y-2.5 flex-1 flex flex-col">
            <div className="flex items-center justify-between">
              <h3 className="text-xs font-bold uppercase tracking-wider text-slate-500">
                {t('support.overview.recentActivity', { defaultValue: 'Recent Support Activity' })}
              </h3>
              {overviewTickets.length > 0 && (
                <span className="text-[11px] font-medium text-slate-400">
                  {t('support.overview.latestOf', {
                    shown: recentOverviewTickets.length,
                    total: overviewTickets.length,
                    defaultValue: `Latest ${recentOverviewTickets.length} of ${overviewTickets.length}`,
                  })}
                </span>
              )}
            </div>

            {loadingOverview ? (
              <div className="space-y-2.5">
                {[1, 2, 3].map((i) => (
                  <div key={i} className="h-20 rounded-xl bg-slate-50 border border-slate-200/70 animate-pulse" />
                ))}
              </div>
            ) : recentOverviewTickets.length === 0 ? (
              <div className="flex-1 flex flex-col items-center justify-center text-center py-6 px-4 rounded-xl bg-slate-50/70 border border-dashed border-slate-200">
                <LifeBuoy className="w-8 h-8 text-emerald-500/50 mb-2" />
                <p className="text-xs font-semibold text-slate-700">
                  {t('support.overview.emptyTitle', { defaultValue: "You haven't submitted any support tickets yet." })}
                </p>
                <p className="text-[11px] text-slate-500 mt-1">
                  {t('support.overview.emptyDesc', { defaultValue: 'Submit a ticket on the left and track updates right here.' })}
                </p>
              </div>
            ) : (
              <div className="space-y-2.5">
                {recentOverviewTickets.map((ticket) => (
                  <div
                    key={ticket.id}
                    className="p-3.5 rounded-xl bg-slate-50/70 hover:bg-emerald-50/40 border border-slate-200/80 hover:border-emerald-200 transition-all space-y-2"
                  >
                    <div className="flex items-center justify-between gap-2 flex-wrap">
                      <span className="font-mono text-[11px] font-bold text-emerald-800 bg-white border border-emerald-200 px-2 py-0.5 rounded-md">
                        {ticket.ticketNumber}
                      </span>
                      <div className="flex items-center gap-1.5">
                        <span
                          className={`text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full border ${getPriorityBadgeClasses(
                            ticket.priority
                          )}`}
                        >
                          {t(`support.priorities.${ticket.priority}`)}
                        </span>
                        <span
                          className={`text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full border ${getStatusBadgeClasses(
                            ticket.status
                          )}`}
                        >
                          {t(`support.statuses.${ticket.status}`)}
                        </span>
                      </div>
                    </div>

                    <p className="text-xs font-bold text-slate-900 line-clamp-1">
                      {ticket.subject}
                    </p>

                    <div className="flex items-center justify-between gap-2 text-[11px] text-slate-500">
                      <span className="inline-flex items-center gap-1 truncate">
                        <Clock className="w-3 h-3 text-slate-400 flex-shrink-0" />
                        {formatDateTime(ticket.updatedAt || ticket.createdAt, i18n.language)}
                      </span>
                      <button
                        type="button"
                        onClick={() => openTicketDetails(ticket.id)}
                        className="inline-flex items-center gap-1 text-xs font-semibold text-emerald-700 hover:text-emerald-900 whitespace-nowrap flex-shrink-0"
                      >
                        <Eye className="w-3.5 h-3.5" />
                        <span>{t('support.overview.viewTicket', { defaultValue: 'View Ticket' })}</span>
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            )}
          </div>

          {/* Support Status Guide */}
          <div className="p-3.5 rounded-xl bg-emerald-50/60 border border-emerald-100 space-y-2 mt-auto">
            <p className="text-[11px] font-bold uppercase tracking-wider text-emerald-900">
              {t('support.overview.statusGuideTitle', { defaultValue: 'Support Status Guide' })}
            </p>
            <ul className="space-y-1.5 text-[11px] text-slate-600">
              <li className="flex items-start gap-2">
                <span className="w-2 h-2 rounded-full bg-emerald-400 mt-1 flex-shrink-0" />
                <span>
                  <strong className="text-slate-800">{t('support.statuses.OPEN', { defaultValue: 'Open' })}</strong> – {t('support.overview.statusOpenDesc', { defaultValue: 'Waiting for administrator review.' })}
                </span>
              </li>
              <li className="flex items-start gap-2">
                <span className="w-2 h-2 rounded-full bg-emerald-900 mt-1 flex-shrink-0" />
                <span>
                  <strong className="text-slate-800">{t('support.statuses.IN_PROGRESS', { defaultValue: 'In Progress' })}</strong> – {t('support.overview.statusInProgressDesc', { defaultValue: 'Support team is working on it.' })}
                </span>
              </li>
              <li className="flex items-start gap-2">
                <span className="w-2 h-2 rounded-full bg-emerald-600 mt-1 flex-shrink-0" />
                <span>
                  <strong className="text-slate-800">{t('support.statuses.RESOLVED', { defaultValue: 'Resolved' })}</strong> – {t('support.overview.statusResolvedDesc', { defaultValue: 'Issue has been addressed.' })}
                </span>
              </li>
            </ul>
          </div>

          {/* View All Tickets Action */}
          <Button
            type="button"
            variant="outline"
            size="sm"
            onClick={() => scrollToTickets('ALL')}
            className="w-full justify-center hover:border-emerald-500 hover:text-emerald-800"
          >
            <span>{t('support.overview.viewAllTickets', { defaultValue: 'View All Tickets' })}</span>
            <ArrowRight className="w-3.5 h-3.5 ml-1.5" />
          </Button>
        </div>
      </div>

      {/* ================================================================ */}
      {/* C. MY SUPPORT TICKETS                                            */}
      {/* ================================================================ */}
      <div
        id="my-support-tickets"
        ref={ticketsSectionRef}
        className="bg-white rounded-2xl border border-slate-200/80 shadow-sm p-6 sm:p-7 space-y-5 scroll-mt-24"
      >
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h2 className="text-lg font-bold text-slate-900 flex items-center gap-2">
              <Sparkles className="w-5 h-5 text-emerald-600" />
              {t('support.myTicketsTitle')}
            </h2>
            <p className="text-xs text-slate-500 mt-0.5">
              {t('support.myTicketsSubtitle')}
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <div className="inline-flex flex-wrap p-1 rounded-xl bg-slate-100 border border-slate-200/80">
              {['ALL', ...TICKET_STATUSES].map((st) => (
                <button
                  key={st}
                  type="button"
                  onClick={() => setStatusFilter(st)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition-all ${
                    statusFilter === st
                      ? 'bg-emerald-600 text-white shadow-sm'
                      : 'text-slate-600 hover:text-emerald-800'
                  }`}
                >
                  {st === 'ALL' ? t('support.filters.all') : t(`support.statuses.${st}`)}
                </button>
              ))}
            </div>

            <button
              type="button"
              onClick={loadMyTickets}
              disabled={loadingTickets}
              className="p-2 rounded-xl border border-slate-200 bg-white text-emerald-700 hover:bg-emerald-50 transition-colors"
              title={t('common.refresh')}
            >
              <RefreshCw className={`h-4 w-4 ${loadingTickets ? 'animate-spin' : ''}`} />
            </button>
          </div>
        </div>

        {ticketsError && (
          <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-xs sm:text-sm text-rose-800 flex items-center justify-between">
            <span>{ticketsError}</span>
            <Button variant="outline" size="sm" onClick={loadMyTickets}>
              {t('common.refresh')}
            </Button>
          </div>
        )}

        {loadingTickets ? (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {[...Array(4)].map((_, idx) => (
              <div
                key={idx}
                className="h-40 rounded-2xl border border-slate-200 bg-slate-50 animate-pulse"
              />
            ))}
          </div>
        ) : tickets.length === 0 ? (
          <div className="py-12 text-center border border-dashed border-slate-200 rounded-2xl bg-slate-50/50">
            <LifeBuoy className="w-10 h-10 text-emerald-500/60 mx-auto mb-3" />
            <p className="text-sm font-semibold text-slate-700">
              {t('support.emptyTicketsTitle')}
            </p>
            <p className="text-xs text-slate-500 mt-1">
              {t('support.emptyTicketsDesc')}
            </p>
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            {tickets.map((ticket) => (
              <div
                key={ticket.id}
                onClick={() => openTicketDetails(ticket.id)}
                className="group cursor-pointer rounded-2xl border border-slate-200/90 bg-white p-5 shadow-sm transition-all duration-200 hover:-translate-y-0.5 hover:border-emerald-300 hover:shadow-card flex flex-col justify-between gap-3"
              >
                <div className="space-y-2.5">
                  <div className="flex items-center justify-between gap-2 flex-wrap">
                    <span className="font-mono text-xs font-bold text-emerald-800 bg-emerald-50 border border-emerald-200 px-2.5 py-0.5 rounded-lg">
                      {ticket.ticketNumber}
                    </span>
                    <div className="flex items-center gap-1.5">
                      <span
                        className={`text-[10px] font-bold uppercase tracking-wider px-2.5 py-0.5 rounded-full border ${getPriorityBadgeClasses(
                          ticket.priority
                        )}`}
                      >
                        {t(`support.priorities.${ticket.priority}`)}
                      </span>
                      <span
                        className={`text-[10px] font-bold uppercase tracking-wider px-2.5 py-0.5 rounded-full border ${getStatusBadgeClasses(
                          ticket.status
                        )}`}
                      >
                        {t(`support.statuses.${ticket.status}`)}
                      </span>
                    </div>
                  </div>

                  <h3 className="font-bold text-base text-slate-900 group-hover:text-emerald-700 transition-colors line-clamp-1">
                    {ticket.subject}
                  </h3>

                  <p className="text-xs font-medium text-emerald-700">
                    {t(`support.categories.${ticket.category}`, ticket.categoryDisplayName)}
                  </p>

                  <p className="text-xs text-slate-600 line-clamp-2 leading-relaxed">
                    {ticket.descriptionPreview}
                  </p>

                  {ticket.status === 'RESOLVED' && (
                    <div className="rounded-xl bg-emerald-50 border border-emerald-200 p-2.5 text-xs text-emerald-900">
                      <p className="font-bold flex items-center gap-1.5">
                        <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600 flex-shrink-0" />
                        <span>{t('support.messages.ticketResolved')}</span>
                      </p>
                      {(ticket.resolutionMessage || ticket.adminResponse) && (
                        <p className="mt-1 text-[11px] text-emerald-800 line-clamp-2">
                          {ticket.resolutionMessage || ticket.adminResponse}
                        </p>
                      )}
                    </div>
                  )}
                </div>

                <div className="pt-3 border-t border-slate-100 flex flex-wrap items-center justify-between gap-2 text-[11px] text-slate-500">
                  <span className="inline-flex items-center gap-1">
                    <Clock className="h-3 w-3 text-slate-400" />
                    {t('support.card.submitted')}: {formatDateTime(ticket.createdAt, i18n.language)}
                  </span>
                  <span>
                    {t('support.card.updated')}: {formatDateTime(ticket.updatedAt, i18n.language)}
                  </span>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>

      {/* ================================================================ */}
      {/* TICKET DETAIL MODAL                                              */}
      {/* ================================================================ */}
      <Modal
        isOpen={Boolean(selectedTicket)}
        onClose={() => setSelectedTicket(null)}
        title={
          selectedTicket?.ticketNumber
            ? `${selectedTicket.ticketNumber} — ${selectedTicket.subject}`
            : t('support.detail.title')
        }
        subtitle={
          selectedTicket?.category
            ? t(`support.categories.${selectedTicket.category}`)
            : ''
        }
        maxWidth="max-w-2xl"
      >
        {detailLoading ? (
          <div className="py-12 text-center text-sm text-slate-500">{t('common.loading')}</div>
        ) : detailError ? (
          <div className="rounded-xl bg-rose-50 border border-rose-200 p-4 text-sm text-rose-800">
            {detailError}
          </div>
        ) : (
          selectedTicket && (
            <div className="space-y-5">
              {/* Status & Priority Badges */}
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-2">
                  <span
                    className={`text-xs font-bold uppercase tracking-wider px-3 py-1 rounded-full border ${getStatusBadgeClasses(
                      selectedTicket.status
                    )}`}
                  >
                    {t(`support.statuses.${selectedTicket.status}`)}
                  </span>
                  <span
                    className={`text-xs font-bold uppercase tracking-wider px-3 py-1 rounded-full border ${getPriorityBadgeClasses(
                      selectedTicket.priority
                    )}`}
                  >
                    {t(`support.priorities.${selectedTicket.priority}`)}
                  </span>
                </div>

                <div className="text-xs text-slate-500">
                  {t('support.card.submitted')}: {formatDateTime(selectedTicket.createdAt, i18n.language)}
                </div>
              </div>

              {/* Resolved Banner */}
              {selectedTicket.status === 'RESOLVED' && (
                <div className="rounded-xl border border-emerald-300 bg-emerald-50 p-4 space-y-1.5">
                  <div className="flex items-center gap-2 text-sm font-bold text-emerald-900">
                    <CheckCircle2 className="h-5 w-5 text-emerald-600" />
                    <span>{t('support.messages.ticketResolved')}</span>
                  </div>
                  {(selectedTicket.resolutionMessage || selectedTicket.adminResponse) && (
                    <p className="text-xs sm:text-sm text-emerald-900 leading-relaxed pl-7">
                      {selectedTicket.resolutionMessage || selectedTicket.adminResponse}
                    </p>
                  )}
                  {selectedTicket.resolvedAt && (
                    <p className="text-[11px] text-emerald-700 pl-7">
                      {t('support.detail.resolvedOn')}:{' '}
                      {formatDateTime(selectedTicket.resolvedAt, i18n.language)}
                    </p>
                  )}
                </div>
              )}

              {/* Full Description */}
              <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4 space-y-1.5">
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

              {/* Conversation / Admin Responses */}
              <div className="space-y-2.5">
                <h4 className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                  <MessageSquare className="h-3.5 w-3.5 text-emerald-600" />
                  {t('support.detail.conversation')}
                </h4>

                {(selectedTicket.replies || []).length === 0 ? (
                  selectedTicket.adminResponse ? (
                    <div className="rounded-xl border border-emerald-200 bg-emerald-50/50 p-3.5 text-xs sm:text-sm text-slate-800">
                      <p className="font-bold text-emerald-900 text-xs mb-1">
                        {t('support.detail.adminResponse')}
                      </p>
                      <p className="whitespace-pre-wrap">{selectedTicket.adminResponse}</p>
                    </div>
                  ) : (
                    <p className="text-xs text-slate-400 italic py-2">
                      {t('support.detail.noRepliesYet')}
                    </p>
                  )
                ) : (
                  <div className="space-y-2.5 max-h-56 overflow-y-auto pr-1">
                    {selectedTicket.replies.map((reply) => {
                      const isAdmin = reply.senderRole === 'ADMIN';
                      return (
                        <div
                          key={reply.id}
                          className={`rounded-xl border p-3.5 text-xs sm:text-sm ${
                            isAdmin
                              ? 'border-emerald-200 bg-emerald-50/60'
                              : 'border-slate-200 bg-white'
                          }`}
                        >
                          <div className="flex items-center justify-between gap-2 mb-1">
                            <span className="font-bold text-slate-900 flex items-center gap-1.5">
                              {reply.senderName}
                              <span
                                className={`text-[10px] font-bold uppercase px-2 py-0.5 rounded-full ${
                                  isAdmin
                                    ? 'bg-emerald-600 text-white'
                                    : 'bg-slate-200 text-slate-700'
                                }`}
                              >
                                {isAdmin ? t('support.detail.supportTeam') : t('support.detail.you')}
                              </span>
                            </span>
                            <span className="text-[11px] text-slate-400">
                              {formatDateTime(reply.createdAt, i18n.language)}
                            </span>
                          </div>
                          <p className="text-slate-700 whitespace-pre-wrap leading-relaxed">
                            {reply.message}
                          </p>
                        </div>
                      );
                    })}
                  </div>
                )}

                {/* User Follow-up Reply Form */}
                {selectedTicket.status !== 'CLOSED' && (
                  <form onSubmit={handleSendReply} className="pt-2 space-y-2">
                    <textarea
                      rows={2}
                      value={replyMessage}
                      onChange={(e) => {
                        setReplyMessage(e.target.value);
                        if (replyError) setReplyError('');
                      }}
                      placeholder={t('support.detail.replyPlaceholder')}
                      className="w-full rounded-xl border border-slate-200 px-3 py-2 text-xs sm:text-sm focus:border-emerald-500 focus:outline-none focus:ring-2 focus:ring-emerald-500/20"
                    />
                    {replyError && (
                      <p className="text-xs font-medium text-rose-600">{replyError}</p>
                    )}
                    <div className="flex justify-end">
                      <Button
                        type="submit"
                        size="sm"
                        loading={sendingReply}
                        disabled={sendingReply}
                        icon={Send}
                      >
                        {t('support.detail.sendReply')}
                      </Button>
                    </div>
                  </form>
                )}
              </div>

              {/* Ticket Status History */}
              {(selectedTicket.history || []).length > 0 && (
                <div className="space-y-2 border-t border-slate-100 pt-4">
                  <h4 className="text-xs font-bold uppercase tracking-wider text-slate-500 flex items-center gap-1.5">
                    <History className="h-3.5 w-3.5 text-emerald-600" />
                    {t('support.detail.history')}
                  </h4>
                  <div className="space-y-2">
                    {selectedTicket.history.map((h) => (
                      <div
                        key={h.id}
                        className="flex items-start justify-between gap-3 text-xs rounded-lg bg-slate-50 px-3 py-2 border border-slate-100"
                      >
                        <div>
                          <span className="font-semibold text-slate-800">
                            {t(`support.statuses.${h.newStatus}`, h.newStatus)}
                          </span>
                          {h.note && <span className="text-slate-600"> — {h.note}</span>}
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

export default SupportPage;
