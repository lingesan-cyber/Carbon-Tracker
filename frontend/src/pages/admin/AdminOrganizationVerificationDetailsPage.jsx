import React, { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useTranslation } from 'react-i18next';
import {
  AlertCircle,
  ArrowLeft,
  Building2,
  Calendar,
  CheckCircle2,
  Clock,
  Download,
  Eye,
  FileText,
  History,
  MapPin,
  Phone,
  ShieldCheck,
  Users,
  XCircle,
} from 'lucide-react';
import Card from '../../components/common/Card';
import Button from '../../components/common/Button';
import Modal from '../../components/common/Modal';
import { adminService } from '../../services/adminService';
import { useNotification } from '../../context/NotificationContext';
import { formatDate } from '../../utils/emissionCalculator';

const formatFileSize = (bytes) => {
  if (!bytes && bytes !== 0) return '-';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
};

const formatDateTime = (iso) => {
  if (!iso) return '-';
  try {
    return new Date(iso).toLocaleString();
  } catch {
    return formatDate(iso);
  }
};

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

const InfoRow = ({ label, value }) => (
  <div className="py-2.5 border-b border-slate-100 last:border-b-0 flex flex-col sm:flex-row sm:items-center justify-between gap-1">
    <span className="text-xs font-semibold uppercase tracking-wider text-slate-500">{label}</span>
    <span className="text-sm font-semibold text-slate-900 break-words sm:text-right">{value || '-'}</span>
  </div>
);

const AdminOrganizationVerificationDetailsPage = () => {
  const { organizationId } = useParams();
  const { t } = useTranslation();
  const { showNotification } = useNotification();

  const [details, setDetails] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Document preview modal state
  const [previewDoc, setPreviewDoc] = useState(null);
  const [previewUrl, setPreviewUrl] = useState('');
  const [previewLoading, setPreviewLoading] = useState(false);

  // Approve & Reject modals
  const [approveModalOpen, setApproveModalOpen] = useState(false);
  const [rejectModalOpen, setRejectModalOpen] = useState(false);
  const [rejectionReason, setRejectionReason] = useState('');
  const [submittingAction, setSubmittingAction] = useState(false);

  const getDocumentTypeLabel = useCallback(
    (docType) =>
      t(`adminOrgVerification.docTypes.${docType}`, { defaultValue: docType }),
    [t]
  );

  const getVerificationStatusLabel = useCallback(
    (status) => {
      switch (status) {
        case 'APPROVED':
          return t('adminOrgVerification.status.approved');
        case 'REJECTED':
          return t('adminOrgVerification.status.rejected');
        case 'PENDING':
          return t('adminOrgVerification.status.pending');
        default:
          return status;
      }
    },
    [t]
  );

  const getAccountStatusLabel = useCallback(
    (status) =>
      t(`adminOrgVerification.accountStatus.${status}`, { defaultValue: status }),
    [t]
  );

  const loadDetails = useCallback(async () => {
    try {
      setLoading(true);
      setError('');
      const res = await adminService.getOrganizationVerificationDetails(organizationId);
      setDetails(res);
    } catch (err) {
      setError(err.response?.data?.message || t('common.error', { defaultValue: 'Failed to load application details.' }));
    } finally {
      setLoading(false);
    }
  }, [organizationId, t]);

  useEffect(() => {
    loadDetails();
  }, [loadDetails]);

  useEffect(() => {
    return () => {
      if (previewUrl) {
        URL.revokeObjectURL(previewUrl);
      }
    };
  }, [previewUrl]);

  const closePreview = () => {
    if (previewUrl) {
      URL.revokeObjectURL(previewUrl);
    }
    setPreviewUrl('');
    setPreviewDoc(null);
  };

  const isWordDocument = (doc) => {
    if (!doc) return false;
    const type = String(doc.contentType || '').toLowerCase();
    const name = String(doc.originalFileName || '').toLowerCase();
    return (
      type === 'application/msword' ||
      type === 'application/vnd.ms-word' ||
      type === 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' ||
      name.endsWith('.doc') ||
      name.endsWith('.docx')
    );
  };

  const handlePreviewDocument = async (doc) => {
    if (isWordDocument(doc)) {
      if (previewUrl) {
        URL.revokeObjectURL(previewUrl);
      }
      setPreviewUrl('');
      setPreviewDoc(doc);
      return;
    }
    try {
      setPreviewLoading(true);
      setPreviewDoc(doc);
      const blob = await adminService.fetchOrganizationDocumentBlob(organizationId, doc.id, 'preview');
      const typedBlob = new Blob([blob], { type: doc.contentType || blob.type });
      const url = URL.createObjectURL(typedBlob);
      setPreviewUrl(url);
    } catch (err) {
      setPreviewDoc(null);
      showNotification(
        err.response?.data?.message ||
          t('adminOrgVerification.errors.previewFailed', { defaultValue: 'Unable to preview document.' }),
        'error'
      );
    } finally {
      setPreviewLoading(false);
    }
  };

  const handleDownloadDocument = async (doc) => {
    try {
      const blob = await adminService.fetchOrganizationDocumentBlob(organizationId, doc.id, 'download');
      const url = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = url;
      link.download = doc.originalFileName || 'document';
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    } catch (err) {
      showNotification(
        err.response?.data?.message ||
          t('adminOrgVerification.errors.downloadFailed', { defaultValue: 'Unable to download document.' }),
        'error'
      );
    }
  };

  const handleApprove = async () => {
    try {
      setSubmittingAction(true);
      const updated = await adminService.approveOrganizationVerification(organizationId);
      setDetails(updated);
      setApproveModalOpen(false);
      showNotification(
        t('adminOrgVerification.messages.approved', {
          defaultValue: 'Organization approved successfully and approval email dispatched.',
        }),
        'success'
      );
    } catch (err) {
      showNotification(
        err.response?.data?.message ||
          t('adminOrgVerification.errors.approveFailed', { defaultValue: 'Failed to approve organization.' }),
        'error'
      );
    } finally {
      setSubmittingAction(false);
    }
  };

  const handleReject = async () => {
    if (!rejectionReason.trim()) {
      showNotification(
        t('adminOrgVerification.validation.reasonRequired', {
          defaultValue: 'Please enter a rejection reason before submitting.',
        }),
        'error'
      );
      return;
    }

    try {
      setSubmittingAction(true);
      const updated = await adminService.rejectOrganizationVerification(organizationId, rejectionReason.trim());
      setDetails(updated);
      setRejectModalOpen(false);
      setRejectionReason('');
      showNotification(
        t('adminOrgVerification.messages.rejected', {
          defaultValue: 'Application rejected and applicant notified with the provided reason.',
        }),
        'info'
      );
    } catch (err) {
      showNotification(
        err.response?.data?.message ||
          t('adminOrgVerification.errors.rejectFailed', { defaultValue: 'Failed to reject application.' }),
        'error'
      );
    } finally {
      setSubmittingAction(false);
    }
  };

  if (loading) {
    return (
      <div className="p-8 text-center text-slate-500">
        {t('common.loading', { defaultValue: 'Loading...' })}
      </div>
    );
  }

  if (error || !details) {
    return (
      <div className="space-y-4">
        <Link
          to="/admin/organization-verification"
          className="inline-flex items-center gap-2 text-sm font-semibold text-emerald-700 hover:underline"
        >
          <ArrowLeft className="w-4 h-4" />
          <span>{t('adminOrgVerification.backToList', { defaultValue: 'Back to Organization Verification' })}</span>
        </Link>
        <div className="p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-700 text-sm flex items-center gap-2">
          <AlertCircle className="w-5 h-5 flex-shrink-0" />
          <span>{error || t('adminOrgVerification.errors.notFound')}</span>
        </div>
      </div>
    );
  }

  const isPending = details.verificationStatus === 'PENDING';
  const docAvailability = details.requiredDocumentsStatus || {};

  return (
    <div className="space-y-6 animate-fade-in pb-16">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link
          to="/admin/organization-verification"
          className="inline-flex items-center gap-2 px-3.5 py-2 rounded-xl bg-white border border-slate-200 hover:border-emerald-300 text-xs sm:text-sm font-semibold text-slate-700 hover:text-emerald-700 shadow-sm"
        >
          <ArrowLeft className="w-4 h-4 text-emerald-600" />
          <span>{t('adminOrgVerification.backToList', { defaultValue: 'Back to Organization Verification' })}</span>
        </Link>

        <span
          className={`inline-flex items-center gap-1.5 px-3 py-1 rounded-full text-xs font-bold border ${statusBadgeClass(
            details.verificationStatus
          )}`}
        >
          {details.verificationStatus === 'APPROVED' && <CheckCircle2 className="w-3.5 h-3.5" />}
          {details.verificationStatus === 'REJECTED' && <XCircle className="w-3.5 h-3.5" />}
          {details.verificationStatus === 'PENDING' && <Clock className="w-3.5 h-3.5" />}
          <span>{getVerificationStatusLabel(details.verificationStatus)}</span>
        </span>
      </div>

      {/* Application Summary Header */}
      <Card className="p-6">
        <div className="flex flex-col md:flex-row md:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl font-extrabold text-slate-900">
              {details.legalOrganizationName || details.organizationName}
            </h1>
            <p className="text-sm text-slate-500 mt-1">
              {details.organizationName} • {details.email}
            </p>
          </div>
          <div className="flex flex-wrap gap-3 text-xs text-slate-600">
            <span className="px-3 py-1.5 rounded-lg bg-slate-100 font-semibold">
              {t('adminOrgVerification.details.accountStatus', { defaultValue: 'Account' })}: {getAccountStatusLabel(details.accountStatus)}
            </span>
            <span className="px-3 py-1.5 rounded-lg bg-emerald-50 text-emerald-800 border border-emerald-200 font-semibold">
              {t('adminOrgVerification.details.submittedOn', { defaultValue: 'Submitted' })}: {formatDateTime(details.submittedAt)}
            </span>
          </div>
        </div>

        {details.rejectionReason && (
          <div className="mt-4 p-4 rounded-xl bg-rose-50 border border-rose-200 text-rose-900 text-sm">
            <p className="font-bold text-xs uppercase tracking-wider text-rose-700 mb-1">
              {t('adminOrgVerification.details.rejectionReason', { defaultValue: 'Rejection Reason' })}
            </p>
            <p>{details.rejectionReason}</p>
          </div>
        )}
      </Card>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* 1. Organization Information */}
        <Card className="p-6 space-y-3">
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2 border-b border-slate-100 pb-3">
            <Building2 className="w-4 h-4 text-emerald-600" />
            <span>{t('adminOrgVerification.sections.organizationInfo', { defaultValue: '1. Organization Information' })}</span>
          </h2>
          <div>
            <InfoRow label={t('org.register.fields.legalName', { defaultValue: 'Legal Organization Name' })} value={details.legalOrganizationName} />
            <InfoRow label={t('org.auth.orgName', { defaultValue: 'Organization Name' })} value={details.organizationName} />
            <InfoRow label={t('org.register.fields.organizationType', { defaultValue: 'Organization Type' })} value={details.organizationType} />
            <InfoRow label={t('org.register.fields.industry', { defaultValue: 'Industry / Sector' })} value={details.industry} />
            <InfoRow label={t('org.register.fields.website', { defaultValue: 'Official Website' })} value={details.website} />
          </div>
        </Card>

        {/* 2. Contact Information */}
        <Card className="p-6 space-y-3">
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2 border-b border-slate-100 pb-3">
            <Phone className="w-4 h-4 text-emerald-600" />
            <span>{t('adminOrgVerification.sections.contactInfo', { defaultValue: '2. Contact Information' })}</span>
          </h2>
          <div>
            <InfoRow label={t('org.register.fields.contactPersonName', { defaultValue: 'Authorized Contact Person' })} value={details.contactPersonName} />
            <InfoRow label={t('org.register.fields.designation', { defaultValue: 'Designation / Job Title' })} value={details.contactPersonDesignation} />
            <InfoRow label={t('org.register.fields.officialEmail', { defaultValue: 'Official Organization Email' })} value={details.email} />
            <InfoRow label={t('org.register.fields.mobileNumber', { defaultValue: 'Mobile Number' })} value={details.contactPhone} />
            <InfoRow label={t('org.register.fields.alternatePhone', { defaultValue: 'Alternate Contact Number' })} value={details.alternateContactPhone} />
          </div>
        </Card>

        {/* 3. Organization Address */}
        <Card className="p-6 space-y-3">
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2 border-b border-slate-100 pb-3">
            <MapPin className="w-4 h-4 text-emerald-600" />
            <span>{t('adminOrgVerification.sections.addressInfo', { defaultValue: '3. Organization Address' })}</span>
          </h2>
          <div>
            <InfoRow label={t('org.register.fields.country', { defaultValue: 'Country' })} value={details.country} />
            <InfoRow label={t('org.register.fields.stateProvince', { defaultValue: 'State / Province' })} value={details.stateProvince} />
            <InfoRow label={t('org.register.fields.city', { defaultValue: 'City' })} value={details.city} />
            <InfoRow label={t('org.register.fields.postalCode', { defaultValue: 'Postal Code' })} value={details.postalCode} />
            <InfoRow label={t('org.register.fields.completeAddress', { defaultValue: 'Complete Office Address' })} value={details.address} />
          </div>
        </Card>

        {/* 4 & 5. Registration/Tax & Employee Size */}
        <div className="space-y-6">
          <Card className="p-6 space-y-3">
            <h2 className="text-base font-bold text-slate-900 flex items-center gap-2 border-b border-slate-100 pb-3">
              <ShieldCheck className="w-4 h-4 text-emerald-600" />
              <span>{t('adminOrgVerification.sections.registrationTax', { defaultValue: '4. Registration and Tax Information' })}</span>
            </h2>
            <div>
              <InfoRow label={t('org.register.fields.registrationNumber', { defaultValue: 'Registration Number' })} value={details.registrationNumber} />
              <InfoRow label={t('org.register.fields.taxId', { defaultValue: 'GSTIN / Tax ID' })} value={details.taxId} />
              <InfoRow
                label={t('adminOrgVerification.details.consentStatus', { defaultValue: 'Verification Consent' })}
                value={
                  details.consentAccepted
                    ? t('adminOrgVerification.details.consentAccepted', { date: formatDateTime(details.consentAcceptedAt) })
                    : t('adminOrgVerification.details.consentNotRecorded')
                }
              />
            </div>
          </Card>

          <Card className="p-6 space-y-3">
            <h2 className="text-base font-bold text-slate-900 flex items-center gap-2 border-b border-slate-100 pb-3">
              <Users className="w-4 h-4 text-emerald-600" />
              <span>{t('adminOrgVerification.sections.employeeSize', { defaultValue: '5. Employee Size' })}</span>
            </h2>
            <p className="text-lg font-extrabold text-emerald-800">{details.organizationSize || '-'}</p>
          </Card>
        </div>
      </div>

      {/* 6. Submitted Documents */}
      <Card className="p-6 space-y-4">
        <h2 className="text-base font-bold text-slate-900 flex items-center gap-2 border-b border-slate-100 pb-3">
          <FileText className="w-4 h-4 text-emerald-600" />
          <span>{t('adminOrgVerification.sections.submittedDocuments', { defaultValue: '6. Submitted Documents' })}</span>
        </h2>

        {/* Required/Optional Availability Checklist */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
          {[
            { key: 'REGISTRATION_CERTIFICATE', label: t('adminOrgVerification.checklist.REGISTRATION_CERTIFICATE'), required: true },
            { key: 'TAX_DOCUMENT', label: t('adminOrgVerification.checklist.TAX_DOCUMENT'), required: false },
            { key: 'ADDRESS_PROOF', label: t('adminOrgVerification.checklist.ADDRESS_PROOF'), required: true },
            { key: 'SUPPORTING_DOCUMENT', label: t('adminOrgVerification.checklist.SUPPORTING_DOCUMENT'), required: false },
          ].map((item) => {
            const available = Boolean(docAvailability[item.key]);
            return (
              <div
                key={item.key}
                className={`p-3 rounded-xl border text-xs flex items-center justify-between gap-2 ${
                  available
                    ? 'bg-emerald-50/70 border-emerald-200 text-emerald-900'
                    : item.required
                    ? 'bg-amber-50 border-amber-200 text-amber-900'
                    : 'bg-slate-50 border-slate-200 text-slate-600'
                }`}
              >
                <span className="font-semibold">{item.label}</span>
                <span className="font-bold">
                  {available
                    ? t('adminOrgVerification.docs.available', { defaultValue: 'Available' })
                    : t('adminOrgVerification.docs.missing', { defaultValue: 'Not Provided' })}
                </span>
              </div>
            );
          })}
        </div>

        {(details.documents || []).length === 0 ? (
          <p className="text-sm text-slate-500 py-4">
            {t('adminOrgVerification.docs.empty', { defaultValue: 'No documents uploaded for this organization.' })}
          </p>
        ) : (
          <div className="divide-y divide-slate-100 border border-slate-200 rounded-xl overflow-hidden">
            {details.documents.map((doc) => (
              <div
                key={doc.id}
                className="p-4 bg-white flex flex-col sm:flex-row sm:items-center justify-between gap-3"
              >
                <div className="min-w-0">
                  <p className="text-xs font-bold uppercase tracking-wider text-emerald-700">
                    {getDocumentTypeLabel(doc.documentType)}
                  </p>
                  <p className="text-sm font-semibold text-slate-900 truncate mt-0.5">{doc.originalFileName}</p>
                  <p className="text-xs text-slate-500 mt-0.5">
                    {doc.contentType} • {formatFileSize(doc.fileSize)} • {formatDateTime(doc.uploadedAt)}
                  </p>
                </div>
                <div className="flex items-center gap-2 flex-shrink-0">
                  <Button type="button" size="sm" variant="outline" onClick={() => handlePreviewDocument(doc)}>
                    <Eye className="w-4 h-4" />
                    <span>{t('adminOrgVerification.docs.preview', { defaultValue: 'Preview' })}</span>
                  </Button>
                  <Button type="button" size="sm" variant="primary" onClick={() => handleDownloadDocument(doc)}>
                    <Download className="w-4 h-4" />
                    <span>{t('adminOrgVerification.docs.download', { defaultValue: 'Download' })}</span>
                  </Button>
                </div>
              </div>
            ))}
          </div>
        )}
      </Card>

      {/* 7 & 8. Submission Date & Verification History */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <Card className="p-6 space-y-3">
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2 border-b border-slate-100 pb-3">
            <Calendar className="w-4 h-4 text-emerald-600" />
            <span>{t('adminOrgVerification.sections.submissionTimestamp', { defaultValue: '7. Submission Date and Time' })}</span>
          </h2>
          <div>
            <InfoRow label={t('adminOrgVerification.details.submittedAt', { defaultValue: 'Submitted At' })} value={formatDateTime(details.submittedAt)} />
            <InfoRow label={t('adminOrgVerification.details.reviewedAt', { defaultValue: 'Reviewed At' })} value={formatDateTime(details.reviewedAt)} />
            <InfoRow
              label={t('adminOrgVerification.details.reviewedBy', { defaultValue: 'Reviewed By' })}
              value={
                details.reviewedByAdminEmail
                  ? `${details.reviewedByAdminName || t('adminOrgVerification.details.adminFallback')} (${details.reviewedByAdminEmail})`
                  : '-'
              }
            />
          </div>
        </Card>

        <Card className="p-6 space-y-3">
          <h2 className="text-base font-bold text-slate-900 flex items-center gap-2 border-b border-slate-100 pb-3">
            <History className="w-4 h-4 text-emerald-600" />
            <span>{t('adminOrgVerification.sections.verificationHistory', { defaultValue: '8. Verification History' })}</span>
          </h2>
          {(details.verificationHistory || []).length === 0 ? (
            <p className="text-sm text-slate-500">
              {t('adminOrgVerification.history.empty', { defaultValue: 'No verification history entries recorded.' })}
            </p>
          ) : (
            <div className="space-y-3">
              {details.verificationHistory.map((entry) => (
                <div key={entry.id} className="p-3 rounded-xl bg-slate-50 border border-slate-200 text-xs space-y-1">
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-bold text-slate-900">
                      {entry.previousStatus
                        ? `${getVerificationStatusLabel(entry.previousStatus)} → ${getVerificationStatusLabel(entry.newStatus)}`
                        : getVerificationStatusLabel(entry.newStatus)}
                    </span>
                    <span className="text-slate-500">{formatDateTime(entry.createdAt)}</span>
                  </div>
                  {entry.actorEmail && (
                    <p className="text-slate-600">
                      {t('adminOrgVerification.history.actor', { defaultValue: 'Actor' })}: {entry.actorEmail}
                    </p>
                  )}
                  {entry.notes && <p className="text-slate-700">{entry.notes}</p>}
                </div>
              ))}
            </div>
          )}
        </Card>
      </div>

      {/* Bottom Action Bar (Approve / Reject for PENDING applications) */}
      {isPending && (
        <Card className="p-6 border-emerald-200 bg-emerald-50/40">
          <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
            <div>
              <h3 className="text-base font-bold text-slate-900">
                {t('adminOrgVerification.actions.decisionTitle', { defaultValue: 'Administrative Verification Decision' })}
              </h3>
              <p className="text-xs text-slate-600 mt-0.5">
                {t('adminOrgVerification.actions.decisionSubtitle', {
                  defaultValue: 'Approve to activate organization login access, or reject with an explanation.',
                })}
              </p>
            </div>
            <div className="flex flex-wrap items-center gap-3">
              <Button
                type="button"
                variant="danger"
                onClick={() => setRejectModalOpen(true)}
                disabled={submittingAction}
              >
                <XCircle className="w-4 h-4" />
                <span>{t('adminOrgVerification.actions.reject', { defaultValue: 'Reject Application' })}</span>
              </Button>
              <Button
                type="button"
                variant="primary"
                onClick={() => setApproveModalOpen(true)}
                disabled={submittingAction}
              >
                <CheckCircle2 className="w-4 h-4" />
                <span>{t('adminOrgVerification.actions.approve', { defaultValue: 'Approve Organization' })}</span>
              </Button>
            </div>
          </div>
        </Card>
      )}

      {/* Document Preview Modal */}
      <Modal
        isOpen={Boolean(previewDoc)}
        onClose={closePreview}
        title={previewDoc?.originalFileName || t('adminOrgVerification.docs.previewTitle')}
        subtitle={previewDoc ? getDocumentTypeLabel(previewDoc.documentType) : ''}
        maxWidth="max-w-4xl"
        footer={
          <>
            {previewDoc && (
              <Button type="button" variant="outline" onClick={() => handleDownloadDocument(previewDoc)}>
                <Download className="w-4 h-4" />
                <span>{t('adminOrgVerification.docs.download', { defaultValue: 'Download' })}</span>
              </Button>
            )}
            <Button type="button" variant="primary" onClick={closePreview}>
              {t('common.close', { defaultValue: 'Close' })}
            </Button>
          </>
        }
      >
        {previewLoading ? (
          <div className="py-12 text-center text-sm text-slate-500">
            {t('common.loading', { defaultValue: 'Loading...' })}
          </div>
        ) : isWordDocument(previewDoc) ? (
          <div className="py-10 px-6 bg-slate-50 rounded-xl border border-slate-200 text-center space-y-3">
            <div className="w-12 h-12 mx-auto rounded-xl bg-emerald-50 border border-emerald-200 flex items-center justify-center text-emerald-700">
              <FileText className="w-6 h-6" />
            </div>
            <div>
              <p className="text-sm font-bold text-slate-900">{previewDoc?.originalFileName}</p>
              <p className="text-xs text-slate-500 mt-0.5">
                {previewDoc?.contentType} • {formatFileSize(previewDoc?.fileSize)}
              </p>
            </div>
            <p className="text-xs sm:text-sm text-slate-600 max-w-md mx-auto">
              {t('adminOrgVerification.docs.wordPreviewUnavailable', {
                defaultValue:
                  'Inline preview is not available in the browser for Microsoft Word (.doc / .docx) files. Please download the document to inspect it.',
              })}
            </p>
          </div>
        ) : previewUrl && previewDoc?.contentType === 'application/pdf' ? (
          <iframe
            src={previewUrl}
            title={previewDoc.originalFileName}
            className="w-full h-[70vh] rounded-xl border border-slate-200"
          />
        ) : previewUrl ? (
          <div className="flex justify-center bg-slate-50 rounded-xl p-4 border border-slate-200">
            <img
              src={previewUrl}
              alt={previewDoc?.originalFileName || t('adminOrgVerification.docs.previewTitle')}
              className="max-h-[70vh] w-auto rounded-lg object-contain"
            />
          </div>
        ) : null}
      </Modal>

      {/* Approve Confirmation Modal */}
      <Modal
        isOpen={approveModalOpen}
        onClose={() => !submittingAction && setApproveModalOpen(false)}
        title={t('adminOrgVerification.modals.approveTitle', { defaultValue: 'Approve Organization' })}
        maxWidth="max-w-md"
        footer={
          <>
            <Button
              type="button"
              variant="outline"
              onClick={() => setApproveModalOpen(false)}
              disabled={submittingAction}
            >
              {t('common.cancel', { defaultValue: 'Cancel' })}
            </Button>
            <Button
              type="button"
              variant="primary"
              onClick={handleApprove}
              isLoading={submittingAction}
            >
              {t('adminOrgVerification.actions.confirmApprove', { defaultValue: 'Confirm Approval' })}
            </Button>
          </>
        }
      >
        <p className="text-sm text-slate-700 leading-relaxed">
          {t('adminOrgVerification.modals.approveConfirm', {
            defaultValue: 'Are you sure you want to approve this organization?',
          })}
        </p>
      </Modal>

      {/* Reject Confirmation Modal */}
      <Modal
        isOpen={rejectModalOpen}
        onClose={() => !submittingAction && setRejectModalOpen(false)}
        title={t('adminOrgVerification.modals.rejectTitle', { defaultValue: 'Reject Application' })}
        maxWidth="max-w-md"
        footer={
          <>
            <Button
              type="button"
              variant="outline"
              onClick={() => setRejectModalOpen(false)}
              disabled={submittingAction}
            >
              {t('common.cancel', { defaultValue: 'Cancel' })}
            </Button>
            <Button
              type="button"
              variant="danger"
              onClick={handleReject}
              isLoading={submittingAction}
            >
              {t('adminOrgVerification.actions.confirmReject', { defaultValue: 'Confirm Rejection' })}
            </Button>
          </>
        }
      >
        <div className="space-y-3">
          <p className="text-sm text-slate-700">
            {t('adminOrgVerification.modals.rejectDesc', {
              defaultValue: 'Please provide a clear rejection reason. This reason will be saved and emailed to the organization.',
            })}
          </p>
          <textarea
            rows={4}
            required
            value={rejectionReason}
            onChange={(e) => setRejectionReason(e.target.value)}
            placeholder={t('adminOrgVerification.modals.rejectPlaceholder', {
              defaultValue: 'Enter the reason for rejecting this organization verification application...',
            })}
            className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-sm text-slate-800 focus:outline-none focus:ring-2 focus:ring-rose-500"
          />
        </div>
      </Modal>
    </div>
  );
};

export default AdminOrganizationVerificationDetailsPage;
