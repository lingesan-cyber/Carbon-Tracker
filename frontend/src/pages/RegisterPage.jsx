import React, { useState, useEffect, useRef } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useLocation } from 'react-router-dom';
import LanguageSelector from '../components/common/LanguageSelector';
import Modal from '../components/common/Modal';
import {
  Leaf,
  User,
  Building2,
  Mail,
  Lock,
  Eye,
  EyeOff,
  ArrowLeft,
  ArrowRight,
  AlertCircle,
  CheckCircle2,
  Check,
  ShieldCheck,
  FileText,
  Upload,
  Trash2,
  RefreshCw,
  MapPin,
  Phone,
  Globe,
  Briefcase,
  Users,
  Info,
} from 'lucide-react';
import Button from '../components/common/Button';
import { useAuth } from '../context/AuthContext';
import { authService } from '../services/authService';

const ORGANIZATION_TYPES = [
  { value: 'Private Limited', labelKey: 'org.register.orgTypes.privateLimited' },
  { value: 'Public Limited', labelKey: 'org.register.orgTypes.publicLimited' },
  { value: 'Partnership', labelKey: 'org.register.orgTypes.partnership' },
  { value: 'LLP', labelKey: 'org.register.orgTypes.llp' },
  { value: 'Sole Proprietorship', labelKey: 'org.register.orgTypes.soleProprietorship' },
  { value: 'Government Organization', labelKey: 'org.register.orgTypes.government' },
  { value: 'Educational Institution', labelKey: 'org.register.orgTypes.educational' },
  { value: 'NGO / Non-Profit', labelKey: 'org.register.orgTypes.ngo' },
  { value: 'Other', labelKey: 'org.register.orgTypes.other' },
];

const ORGANIZATION_SIZES = [
  { value: '1–10 employees', labelKey: 'org.register.orgSizes.size1_10' },
  { value: '11–50 employees', labelKey: 'org.register.orgSizes.size11_50' },
  { value: '51–200 employees', labelKey: 'org.register.orgSizes.size51_200' },
  { value: '201–500 employees', labelKey: 'org.register.orgSizes.size201_500' },
  { value: '501–1000 employees', labelKey: 'org.register.orgSizes.size501_1000' },
  { value: '1000+ employees', labelKey: 'org.register.orgSizes.size1000Plus' },
];

const WIZARD_STEPS = [
  { number: 1, key: 'organization', defaultLabel: 'Organization' },
  { number: 2, key: 'contact', defaultLabel: 'Contact' },
  { number: 3, key: 'address', defaultLabel: 'Address' },
  { number: 4, key: 'documents', defaultLabel: 'Documents' },
  { number: 5, key: 'security', defaultLabel: 'Security' },
  { number: 6, key: 'consent', defaultLabel: 'Consent' },
];

const MAX_DOCUMENT_SIZE_BYTES = 5 * 1024 * 1024;
const ALLOWED_DOC_EXTENSIONS = ['pdf', 'doc', 'docx', 'jpg', 'jpeg', 'png'];
const ALLOWED_DOC_MIME_TYPES = [
  'application/pdf',
  'application/msword',
  'application/vnd.ms-word',
  'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  'image/jpeg',
  'image/jpg',
  'image/png',
];
const ALLOWED_DOC_ACCEPT =
  '.pdf,.doc,.docx,.jpg,.jpeg,.png,application/pdf,application/msword,application/vnd.openxmlformats-officedocument.wordprocessingml.document,image/jpeg,image/png';
const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

const INITIAL_ORG_FORM = {
  organizationName: '',
  legalOrganizationName: '',
  organizationType: '',
  industry: '',
  registrationNumber: '',
  taxId: '',
  website: '',
  organizationSize: '',
  contactPersonName: '',
  contactPersonDesignation: '',
  email: '',
  contactPhone: '',
  alternateContactPhone: '',
  country: '',
  stateProvince: '',
  city: '',
  postalCode: '',
  address: '',
  password: '',
  confirmPassword: '',
  consentAccepted: false,
};

const formatFileSize = (bytes) => {
  if (!bytes && bytes !== 0) return '';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
};

const RegisterPage = () => {
  const { t, i18n } = useTranslation();
  const location = useLocation();
  const [accountMode, setAccountMode] = useState('individual'); // 'individual' | 'organization'

  // Individual registration state (preserved unchanged)
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [showConfirmPassword, setShowConfirmPassword] = useState(false);

  // Organization verification registration wizard state
  const [orgStep, setOrgStep] = useState(1);
  const [orgForm, setOrgForm] = useState(INITIAL_ORG_FORM);
  const [orgNameTouched, setOrgNameTouched] = useState(false);
  const [showOrgPassword, setShowOrgPassword] = useState(false);
  const [showOrgConfirmPassword, setShowOrgConfirmPassword] = useState(false);
  const [registrationCertificate, setRegistrationCertificate] = useState(null);
  const [taxDocument, setTaxDocument] = useState(null);
  const [addressProof, setAddressProof] = useState(null);
  const [supportingDocuments, setSupportingDocuments] = useState([]);
  const [docErrors, setDocErrors] = useState({});
  const [fieldErrors, setFieldErrors] = useState({});
  const [dragActiveKey, setDragActiveKey] = useState(null);
  const [showSuccessModal, setShowSuccessModal] = useState(false);
  const dragDepthRef = useRef({});

  const [error, setError] = useState('');
  const [successMessage, setSuccessMessage] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);

  const { register, registerOrganization } = useAuth();

  useEffect(() => {
    const params = new URLSearchParams(location.search);
    if (params.get('mode') === 'organization') {
      setAccountMode('organization');
    }
  }, [location.search]);

  const clearDragState = () => {
    dragDepthRef.current = {};
    setDragActiveKey(null);
  };

  const handleModeSwitch = (mode) => {
    if (mode === accountMode) return;
    setAccountMode(mode);
    setError('');
    setSuccessMessage('');
    setDocErrors({});
    setFieldErrors({});
    clearDragState();
  };

  const handleGoogleSignup = () => {
    window.location.href = authService.getGoogleAuthUrl();
  };

  const validateDocumentFile = (file) => {
    if (!file) return null;
    const ext = file.name?.split('.').pop()?.toLowerCase() || '';
    const mime = (file.type || '').toLowerCase();
    const isWordExt = ext === 'doc' || ext === 'docx';
    const isAllowedMime =
      !mime ||
      ALLOWED_DOC_MIME_TYPES.includes(mime) ||
      (isWordExt && mime === 'application/octet-stream');
    if (!ALLOWED_DOC_EXTENSIONS.includes(ext) || !isAllowedMime) {
      return t('org.register.validation.invalidFileType', {
        defaultValue: 'Only PDF, DOC, DOCX, JPG, JPEG, and PNG files are allowed.',
      });
    }
    if (file.size > MAX_DOCUMENT_SIZE_BYTES) {
      return t('org.register.validation.fileTooLarge', {
        defaultValue: 'Each document must not exceed 5 MB.',
      });
    }
    if (file.size === 0) {
      return t('org.register.validation.emptyFile', {
        defaultValue: 'Uploaded file cannot be empty.',
      });
    }
    return null;
  };

  const clearFieldError = (key) => {
    setFieldErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const applySingleFile = (fieldKey, setter, filesList) => {
    const files = Array.from(filesList || []);
    if (!files.length) return;
    if (files.length > 1) {
      setDocErrors((prev) => ({
        ...prev,
        [fieldKey]: t('org.register.validation.singleFileOnly', {
          defaultValue: 'Please drop only one file for this document.',
        }),
      }));
      return;
    }
    const file = files[0];
    const validationError = validateDocumentFile(file);
    if (validationError) {
      setDocErrors((prev) => ({ ...prev, [fieldKey]: validationError }));
      return;
    }
    setDocErrors((prev) => {
      const next = { ...prev };
      delete next[fieldKey];
      return next;
    });
    clearFieldError(fieldKey);
    setError('');
    setter(file);
  };

  const handleSingleFileChange = (fieldKey, setter, e) => {
    applySingleFile(fieldKey, setter, e.target.files);
    e.target.value = '';
  };

  const applySupportingFiles = (filesList) => {
    const files = Array.from(filesList || []);
    if (!files.length) return;

    const validFiles = [];
    for (const file of files) {
      const validationError = validateDocumentFile(file);
      if (validationError) {
        setDocErrors((prev) => ({ ...prev, supportingDocuments: `${file.name}: ${validationError}` }));
        return;
      }
      validFiles.push(file);
    }

    setDocErrors((prev) => {
      const next = { ...prev };
      delete next.supportingDocuments;
      return next;
    });
    setError('');
    setSupportingDocuments((prev) => [...prev, ...validFiles]);
  };

  const handleSupportingFilesChange = (e) => {
    applySupportingFiles(e.target.files);
    e.target.value = '';
  };

  const isFileDragEvent = (e) => {
    const types = e.dataTransfer?.types;
    return Boolean(types && Array.from(types).includes('Files'));
  };

  const getDropZoneProps = (fieldKey, onFilesDrop) => ({
    onDragEnter: (e) => {
      if (!isFileDragEvent(e)) return;
      e.preventDefault();
      e.stopPropagation();
      dragDepthRef.current[fieldKey] = (dragDepthRef.current[fieldKey] || 0) + 1;
      setDragActiveKey(fieldKey);
    },
    onDragOver: (e) => {
      if (!isFileDragEvent(e)) return;
      e.preventDefault();
      e.stopPropagation();
      if (e.dataTransfer) {
        e.dataTransfer.dropEffect = 'copy';
      }
      if (dragActiveKey !== fieldKey) {
        setDragActiveKey(fieldKey);
      }
    },
    onDragLeave: (e) => {
      if (!isFileDragEvent(e)) return;
      e.preventDefault();
      e.stopPropagation();
      const nextDepth = Math.max(0, (dragDepthRef.current[fieldKey] || 0) - 1);
      dragDepthRef.current[fieldKey] = nextDepth;
      if (nextDepth === 0) {
        setDragActiveKey((prev) => (prev === fieldKey ? null : prev));
      }
    },
    onDrop: (e) => {
      e.preventDefault();
      e.stopPropagation();
      dragDepthRef.current[fieldKey] = 0;
      setDragActiveKey((prev) => (prev === fieldKey ? null : prev));
      const files = e.dataTransfer?.files;
      if (files?.length) {
        onFilesDrop(files);
      }
    },
  });

  const handleOrgFieldChange = (field, value) => {
    setOrgForm((prev) => {
      const next = { ...prev, [field]: value };
      if (field === 'legalOrganizationName' && !orgNameTouched) {
        next.organizationName = value;
      }
      return next;
    });
    clearFieldError(field);
    if (field === 'legalOrganizationName' && !orgNameTouched) {
      clearFieldError('organizationName');
    }
    setError('');
  };

  const resetOrganizationForm = () => {
    setOrgForm(INITIAL_ORG_FORM);
    setOrgNameTouched(false);
    setRegistrationCertificate(null);
    setTaxDocument(null);
    setAddressProof(null);
    setSupportingDocuments([]);
    setDocErrors({});
    setFieldErrors({});
    clearDragState();
    setOrgStep(1);
  };

  const validateOrgStep = (step) => {
    const errors = {};

    if (step === 1) {
      if (!orgForm.legalOrganizationName.trim()) {
        errors.legalOrganizationName = t('org.register.validation.legalNameRequired', {
          defaultValue: 'Legal organization name is required.',
        });
      }
      if (!orgForm.organizationName.trim()) {
        errors.organizationName = t('org.register.validation.orgNameRequired', {
          defaultValue: 'Organization name is required.',
        });
      }
      if (!orgForm.organizationType) {
        errors.organizationType = t('org.register.validation.orgTypeRequired', {
          defaultValue: 'Please select an organization type.',
        });
      }
      if (!orgForm.industry.trim()) {
        errors.industry = t('org.register.validation.industryRequired', {
          defaultValue: 'Industry / sector is required.',
        });
      }
      if (!orgForm.organizationSize) {
        errors.organizationSize = t('org.register.validation.orgSizeRequired', {
          defaultValue: 'Please select organization size.',
        });
      }
      if (orgForm.website.trim()) {
        try {
          const parsed = new URL(orgForm.website.trim());
          if (!['http:', 'https:'].includes(parsed.protocol)) {
            errors.website = t('org.register.validation.invalidWebsite', {
              defaultValue: 'Please enter a valid URL starting with http:// or https://.',
            });
          }
        } catch {
          errors.website = t('org.register.validation.invalidWebsite', {
            defaultValue: 'Please enter a valid URL starting with http:// or https://.',
          });
        }
      }
    } else if (step === 2) {
      if (!orgForm.contactPersonName.trim()) {
        errors.contactPersonName = t('org.register.validation.contactPersonRequired', {
          defaultValue: 'Authorized contact person name is required.',
        });
      }
      if (!orgForm.contactPersonDesignation.trim()) {
        errors.contactPersonDesignation = t('org.register.validation.designationRequired', {
          defaultValue: 'Designation / job title is required.',
        });
      }
      if (!orgForm.email.trim()) {
        errors.email = t('org.register.validation.emailRequired', {
          defaultValue: 'Official organization email is required.',
        });
      } else if (!EMAIL_REGEX.test(orgForm.email.trim())) {
        errors.email = t('org.register.validation.invalidEmail', {
          defaultValue: 'Please enter a valid email address.',
        });
      }
      if (!orgForm.contactPhone.trim()) {
        errors.contactPhone = t('org.register.validation.mobileRequired', {
          defaultValue: 'Mobile number with country code is required.',
        });
      }
    } else if (step === 3) {
      if (!orgForm.country.trim()) {
        errors.country = t('org.register.validation.countryRequired', {
          defaultValue: 'Country is required.',
        });
      }
      if (!orgForm.stateProvince.trim()) {
        errors.stateProvince = t('org.register.validation.stateRequired', {
          defaultValue: 'State / province is required.',
        });
      }
      if (!orgForm.city.trim()) {
        errors.city = t('org.register.validation.cityRequired', {
          defaultValue: 'City is required.',
        });
      }
      if (!orgForm.postalCode.trim()) {
        errors.postalCode = t('org.register.validation.postalCodeRequired', {
          defaultValue: 'Postal code is required.',
        });
      }
      if (!orgForm.address.trim()) {
        errors.address = t('org.register.validation.addressRequired', {
          defaultValue: 'Complete office address is required.',
        });
      }
    } else if (step === 4) {
      if (!registrationCertificate) {
        errors.registrationCertificate = t('org.register.validation.regCertRequired', {
          defaultValue: 'Certificate of Incorporation / Organization Registration Certificate is required.',
        });
      }
      if (!addressProof) {
        errors.addressProof = t('org.register.validation.addressProofRequired', {
          defaultValue: 'Organization Address Proof is required.',
        });
      }
    } else if (step === 5) {
      if (!orgForm.password) {
        errors.password = t('org.register.validation.passwordRequired', {
          defaultValue: 'Password is required.',
        });
      } else if (orgForm.password.length < 8) {
        errors.password = t('org.register.validation.passwordLength', {
          defaultValue: 'Password must be at least 8 characters long.',
        });
      }
      if (!orgForm.confirmPassword) {
        errors.confirmPassword = t('org.register.validation.confirmPasswordRequired', {
          defaultValue: 'Please confirm your password.',
        });
      } else if (orgForm.password !== orgForm.confirmPassword) {
        errors.confirmPassword = t('org.register.validation.passwordMismatch', {
          defaultValue: 'Passwords do not match.',
        });
      }
    } else if (step === 6) {
      if (!orgForm.consentAccepted) {
        errors.consentAccepted = t('org.register.validation.consentRequired', {
          defaultValue: 'Please confirm the verification consent checkbox before submitting.',
        });
      }
    }

    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleNextStep = () => {
    setError('');
    if (validateOrgStep(orgStep)) {
      clearDragState();
      setOrgStep((prev) => Math.min(6, prev + 1));
    }
  };

  const handlePreviousStep = () => {
    setError('');
    setFieldErrors({});
    clearDragState();
    setOrgStep((prev) => Math.max(1, prev - 1));
  };

  const handleStepJump = (targetStep) => {
    if (targetStep < orgStep) {
      setError('');
      setFieldErrors({});
      clearDragState();
      setOrgStep(targetStep);
    }
  };

  const handleIndividualSubmit = async (e) => {
    e.preventDefault();
    if (!name.trim() || !email.trim() || !password || !confirmPassword) {
      setError(t('auth.errors.fillRequiredFields'));
      return;
    }

    if (password.length < 8) {
      setError(t('auth.errors.passwordLength'));
      return;
    }

    if (password !== confirmPassword) {
      setError(t('auth.errors.passwordMismatch'));
      return;
    }

    setError('');
    setSuccessMessage('');
    setIsSubmitting(true);

    try {
      await register({ name, email, password });
      setSuccessMessage(t('auth.registerSuccess'));
    } catch (err) {
      setError(
        err.response?.data?.message || err.message || t('auth.errors.registrationFailed')
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleOrganizationSubmit = async (e) => {
    e.preventDefault();
    if (orgStep < 6) {
      handleNextStep();
      return;
    }

    setError('');
    setSuccessMessage('');

    if (!validateOrgStep(6)) {
      return;
    }

    setIsSubmitting(true);
    try {
      const payload = {
        organizationName: orgForm.organizationName.trim(),
        legalOrganizationName: orgForm.legalOrganizationName.trim(),
        organizationType: orgForm.organizationType,
        industry: orgForm.industry.trim(),
        registrationNumber: orgForm.registrationNumber.trim() || null,
        taxId: orgForm.taxId.trim() || null,
        website: orgForm.website.trim() || null,
        organizationSize: orgForm.organizationSize,
        contactPersonName: orgForm.contactPersonName.trim(),
        contactPersonDesignation: orgForm.contactPersonDesignation.trim(),
        email: orgForm.email.trim(),
        contactPhone: orgForm.contactPhone.trim(),
        alternateContactPhone: orgForm.alternateContactPhone.trim() || null,
        country: orgForm.country.trim(),
        stateProvince: orgForm.stateProvince.trim(),
        city: orgForm.city.trim(),
        postalCode: orgForm.postalCode.trim(),
        address: orgForm.address.trim(),
        password: orgForm.password,
        confirmPassword: orgForm.confirmPassword,
        consentAccepted: orgForm.consentAccepted,
        preferredLanguage: i18n.language || 'en',
      };

      const formData = new FormData();
      formData.append('application', new Blob([JSON.stringify(payload)], { type: 'application/json' }));
      formData.append('registrationCertificate', registrationCertificate);
      if (taxDocument) {
        formData.append('taxDocument', taxDocument);
      }
      formData.append('addressProof', addressProof);
      supportingDocuments.forEach((doc) => {
        formData.append('supportingDocuments', doc);
      });

      await registerOrganization(formData);
      resetOrganizationForm();
      setShowSuccessModal(true);
    } catch (err) {
      setError(
        err.response?.data?.message || err.message || t('auth.errors.registrationFailed')
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const renderFieldError = (key) => {
    if (!fieldErrors[key]) return null;
    return (
      <p className="mt-1 text-xs text-rose-600 font-medium flex items-center gap-1">
        <AlertCircle className="w-3.5 h-3.5 flex-shrink-0" />
        <span>{fieldErrors[key]}</span>
      </p>
    );
  };

  const inputBorderClass = (key) =>
    fieldErrors[key]
      ? 'border-rose-400 focus:ring-rose-500 focus:border-rose-500'
      : 'border-slate-300 focus:ring-emerald-500 focus:border-emerald-500';

  const renderSingleDocumentUploader = ({
    fieldKey,
    title,
    subtitle,
    required,
    file,
    onSelect,
    onDropFiles,
    onRemove,
  }) => {
    const inputId = `org-doc-${fieldKey}`;
    const fieldErr = docErrors[fieldKey] || fieldErrors[fieldKey];
    const isDragActive = dragActiveKey === fieldKey;

    return (
      <div
        {...getDropZoneProps(fieldKey, onDropFiles)}
        className={`rounded-xl border p-4 space-y-2.5 transition-all ${
          isDragActive
            ? 'border-emerald-500 bg-emerald-50/80 ring-2 ring-emerald-200'
            : fieldErr
            ? 'border-rose-300 bg-rose-50/40'
            : 'border-slate-200 bg-slate-50/70'
        }`}
      >
        <div className="flex items-start justify-between gap-2">
          <div>
            <p className="text-xs font-bold text-slate-800 flex items-center gap-1.5">
              <FileText className="w-4 h-4 text-emerald-600 flex-shrink-0" />
              <span>{title}</span>
              <span
                className={`text-[10px] font-bold uppercase px-1.5 py-0.5 rounded-md ${
                  required
                    ? 'bg-emerald-100 text-emerald-800'
                    : 'bg-slate-200 text-slate-600'
                }`}
              >
                {required ? t('common.required', { defaultValue: 'Required' }) : t('common.optional', { defaultValue: 'Optional' })}
              </span>
            </p>
            <p className="text-[11px] text-slate-500 mt-0.5">{subtitle}</p>
          </div>
        </div>

        <input
          id={inputId}
          type="file"
          accept={ALLOWED_DOC_ACCEPT}
          onChange={onSelect}
          className="sr-only"
        />

        {file ? (
          <div className="space-y-2">
            <div className="flex flex-wrap items-center justify-between gap-2 rounded-lg bg-white border border-emerald-200 px-3 py-2">
              <div className="min-w-0 flex items-center gap-2">
                <CheckCircle2 className="w-4 h-4 text-emerald-600 flex-shrink-0" />
                <div className="min-w-0">
                  <p className="text-xs font-semibold text-slate-800 truncate">{file.name}</p>
                  <p className="text-[11px] text-emerald-700 font-medium">
                    {formatFileSize(file.size)} • {t('org.register.docs.readyToUpload', { defaultValue: 'Ready to submit' })}
                  </p>
                </div>
              </div>
              <div className="flex items-center gap-2">
                <label
                  htmlFor={inputId}
                  className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-slate-200 bg-white hover:bg-slate-50 text-xs font-semibold text-slate-700 cursor-pointer"
                >
                  <RefreshCw className="w-3.5 h-3.5" />
                  <span>{t('org.register.docs.replace', { defaultValue: 'Replace' })}</span>
                </label>
                <button
                  type="button"
                  onClick={onRemove}
                  className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-rose-200 bg-rose-50 hover:bg-rose-100 text-xs font-semibold text-rose-700"
                >
                  <Trash2 className="w-3.5 h-3.5" />
                  <span>{t('org.register.docs.remove', { defaultValue: 'Remove' })}</span>
                </button>
              </div>
            </div>

            {isDragActive && (
              <div className="flex items-center justify-center gap-2 rounded-lg border border-dashed border-emerald-500 bg-emerald-50 px-3 py-2 text-xs font-semibold text-emerald-800">
                <Upload className="w-4 h-4 text-emerald-600" />
                <span>
                  {t('org.register.docs.dropToReplace', {
                    defaultValue: 'Drop file here to replace existing document',
                  })}
                </span>
              </div>
            )}
          </div>
        ) : (
          <label
            htmlFor={inputId}
            className={`flex items-center justify-center gap-2 rounded-lg border border-dashed px-4 py-3 text-xs font-semibold cursor-pointer transition-colors ${
              isDragActive
                ? 'border-emerald-500 bg-emerald-50 text-emerald-800'
                : 'border-slate-300 bg-white hover:border-emerald-400 hover:bg-emerald-50/40 text-slate-700'
            }`}
          >
            <Upload className="w-4 h-4 text-emerald-600 flex-shrink-0" />
            <span className="text-center">
              {isDragActive
                ? t('org.register.docs.dropHere', { defaultValue: 'Drop file here to upload' })
                : t('org.register.docs.chooseOrDropFile', {
                    defaultValue: 'Drag & drop or choose PDF, DOC, DOCX, JPG, JPEG, or PNG (max 5 MB)',
                  })}
            </span>
          </label>
        )}

        {fieldErr && (
          <p className="text-xs text-rose-600 font-medium flex items-center gap-1">
            <AlertCircle className="w-3.5 h-3.5 flex-shrink-0" />
            <span>{fieldErr}</span>
          </p>
        )}
      </div>
    );
  };

  const totalUploadedDocumentsCount =
    (registrationCertificate ? 1 : 0) +
    (taxDocument ? 1 : 0) +
    (addressProof ? 1 : 0) +
    supportingDocuments.length;

  const currentStepMeta = WIZARD_STEPS[orgStep - 1];

  return (
    <div className="min-h-screen flex bg-slate-50">
      {/* Left Column: Form */}
      <div
        className={`flex-1 flex flex-col justify-center px-4 sm:px-8 lg:px-12 pt-20 pb-12 sm:py-16 relative ${
          accountMode === 'organization' ? 'lg:flex-[1.5]' : ''
        }`}
      >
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

        <div
          className={`${
            accountMode === 'organization' ? 'max-w-3xl' : 'max-w-md'
          } w-full mx-auto space-y-6 animate-fade-in`}
        >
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
                ? t('org.auth.registerTitle', { defaultValue: 'Organization Verification Registration' })
                : t('auth.createAccountTitle')}
            </h2>
            <p className="text-sm text-slate-500 mt-2">
              {accountMode === 'organization'
                ? t('org.auth.registerSubtitle', {
                    defaultValue: 'Submit your organization details and verification documents for admin approval',
                  })
                : t('auth.createAccountSubtitle')}
            </p>
          </div>

          {/* Individual / Organization Toggle */}
          <div className="grid grid-cols-2 p-1 rounded-xl bg-slate-100 border border-slate-200/80 shadow-inner max-w-md">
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

          {successMessage && accountMode === 'individual' && (
            <div className="p-4 rounded-xl bg-emerald-50 border border-emerald-200 text-emerald-800 text-sm flex items-start gap-2.5">
              <CheckCircle2 className="w-5 h-5 flex-shrink-0 text-emerald-600" />
              <div className="space-y-3">
                <p>{successMessage}</p>
                <Link
                  to="/login"
                  className="inline-flex items-center gap-1.5 font-bold text-emerald-700 hover:text-emerald-800 hover:underline"
                >
                  {t('auth.signInNow')}
                  <ArrowRight className="w-4 h-4" />
                </Link>
              </div>
            </div>
          )}

          {accountMode === 'individual' ? (
            <>
              {/* Google Sign Up Button */}
              <button
                type="button"
                onClick={handleGoogleSignup}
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
                <span>{t('auth.signUpWithGoogle', { defaultValue: 'Sign up with Google' })}</span>
              </button>

              {/* Divider */}
              <div className="relative flex items-center justify-center my-1">
                <div className="border-t border-slate-200 w-full" />
                <span className="bg-slate-50 px-3 text-xs uppercase text-slate-400 font-medium tracking-wider whitespace-nowrap">
                  {t('auth.orRegisterWithEmail', { defaultValue: 'Or register with email' })}
                </span>
                <div className="border-t border-slate-200 w-full" />
              </div>

              <form onSubmit={handleIndividualSubmit} className="space-y-4">
                <div>
                  <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                    {t('auth.name')}
                  </label>
                  <div className="relative">
                    <User className="w-5 h-5 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      type="text"
                      required
                      value={name}
                      onChange={(e) => setName(e.target.value)}
                      placeholder={t('auth.namePlaceholder')}
                      className="w-full pl-11 pr-4 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all"
                    />
                  </div>
                </div>

                <div>
                  <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                    {t('auth.email')}
                  </label>
                  <div className="relative">
                    <Mail className="w-5 h-5 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      type="email"
                      required
                      value={email}
                      onChange={(e) => setEmail(e.target.value)}
                      placeholder={t('auth.emailPlaceholder')}
                      className="w-full pl-11 pr-4 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all"
                    />
                  </div>
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3.5">
                  <div>
                    <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                      {t('auth.password')}
                    </label>
                    <div className="relative">
                      <Lock className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                      <input
                        type={showPassword ? 'text' : 'password'}
                        required
                        value={password}
                        onChange={(e) => setPassword(e.target.value)}
                        placeholder={t('auth.passwordPlaceholder')}
                        className="w-full pl-9 pr-10 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all"
                      />
                      <button
                        type="button"
                        onClick={() => setShowPassword((visible) => !visible)}
                        aria-label={showPassword ? t('auth.hidePassword') : t('auth.showPassword')}
                        className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                      >
                        {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                      </button>
                    </div>
                  </div>

                  <div>
                    <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                      {t('org.register.fields.confirmPassword')}
                    </label>
                    <div className="relative">
                      <Lock className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                      <input
                        type={showConfirmPassword ? 'text' : 'password'}
                        required
                        value={confirmPassword}
                        onChange={(e) => setConfirmPassword(e.target.value)}
                        placeholder={t('auth.passwordPlaceholder')}
                        className="w-full pl-9 pr-10 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500 transition-all"
                      />
                      <button
                        type="button"
                        onClick={() => setShowConfirmPassword((visible) => !visible)}
                        aria-label={showConfirmPassword ? t('auth.hidePassword') : t('auth.showPassword')}
                        className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                      >
                        {showConfirmPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                      </button>
                    </div>
                  </div>
                </div>

                <p className="text-[11px] text-slate-500">
                  {t('auth.passwordRequirementNote')}
                </p>

                <Button
                  type="submit"
                  variant="primary"
                  size="lg"
                  className="w-full mt-2"
                  isLoading={isSubmitting}
                >
                  <span>{t('auth.register')}</span>
                  <ArrowRight className="w-4 h-4 ml-1" />
                </Button>
              </form>
            </>
          ) : (
            <div className="space-y-5">
              {/* Step Progress Indicator */}
              <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-4 sm:p-5 space-y-4">
                <div className="flex items-center justify-between gap-2 text-xs">
                  <span className="inline-flex items-center px-2.5 py-1 rounded-full bg-emerald-50 text-emerald-800 border border-emerald-200 font-bold">
                    {t('org.register.wizard.stepOf', {
                      current: orgStep,
                      total: WIZARD_STEPS.length,
                      defaultValue: `Step ${orgStep} of ${WIZARD_STEPS.length}`,
                    })}
                  </span>
                  <span className="font-semibold text-slate-700 truncate">
                    {t(`org.register.wizard.steps.${currentStepMeta.key}`, {
                      defaultValue: currentStepMeta.defaultLabel,
                    })}
                  </span>
                </div>

                {/* Progress Bar Track */}
                <div className="w-full h-1.5 rounded-full bg-slate-100 overflow-hidden">
                  <div
                    className="h-full bg-emerald-600 rounded-full transition-all duration-300"
                    style={{ width: `${(orgStep / WIZARD_STEPS.length) * 100}%` }}
                  />
                </div>

                {/* Responsive 6-Step Indicator */}
                <div className="grid grid-cols-6 gap-1 sm:gap-2">
                  {WIZARD_STEPS.map((step) => {
                    const isCompleted = step.number < orgStep;
                    const isCurrent = step.number === orgStep;
                    const label = t(`org.register.wizard.steps.${step.key}`, {
                      defaultValue: step.defaultLabel,
                    });

                    return (
                      <button
                        key={step.key}
                        type="button"
                        disabled={!isCompleted}
                        onClick={() => handleStepJump(step.number)}
                        className={`flex flex-col items-center text-center gap-1.5 group min-w-0 ${
                          isCompleted ? 'cursor-pointer' : 'cursor-default'
                        }`}
                      >
                        <div
                          className={`w-8 h-8 rounded-full flex items-center justify-center text-xs font-bold transition-all ${
                            isCompleted
                              ? 'bg-emerald-600 text-white shadow-sm group-hover:bg-emerald-700'
                              : isCurrent
                              ? 'bg-emerald-600 text-white ring-4 ring-emerald-100 shadow-sm'
                              : 'bg-slate-200 text-slate-600'
                          }`}
                        >
                          {isCompleted ? <Check className="w-4 h-4" /> : step.number}
                        </div>
                        <span
                          className={`text-[11px] leading-tight truncate w-full hidden sm:block ${
                            isCurrent
                              ? 'font-bold text-emerald-700'
                              : isCompleted
                              ? 'font-semibold text-emerald-700'
                              : 'font-medium text-slate-500'
                          }`}
                        >
                          {label}
                        </span>
                      </button>
                    );
                  })}
                </div>
              </div>

              <form onSubmit={handleOrganizationSubmit} noValidate className="space-y-5">
                {/* STEP 1: Organization Information */}
                {orgStep === 1 && (
                  <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-5 sm:p-6 space-y-4">
                    <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
                      <div className="w-8 h-8 rounded-lg bg-emerald-50 border border-emerald-200 flex items-center justify-center text-emerald-700">
                        <Building2 className="w-4 h-4" />
                      </div>
                      <div>
                        <h3 className="text-sm font-bold text-slate-900">
                          {t('org.register.sections.organizationInfo', { defaultValue: 'A. Organization Information' })}
                        </h3>
                        <p className="text-xs text-slate-500">
                          {t('org.register.sections.organizationInfoSub', {
                            defaultValue: 'Official legal identity, sector classification, and workforce size',
                          })}
                        </p>
                      </div>
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                      <div className="sm:col-span-2">
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.legalName', { defaultValue: 'Legal Organization Name' })} *
                        </label>
                        <input
                          type="text"
                          value={orgForm.legalOrganizationName}
                          onChange={(e) => handleOrgFieldChange('legalOrganizationName', e.target.value)}
                          placeholder={t('org.register.placeholders.legalName')}
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('legalOrganizationName')}`}
                        />
                        {renderFieldError('legalOrganizationName')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.auth.orgName', { defaultValue: 'Organization Name' })} *
                        </label>
                        <input
                          type="text"
                          value={orgForm.organizationName}
                          onChange={(e) => {
                            setOrgNameTouched(true);
                            handleOrgFieldChange('organizationName', e.target.value);
                          }}
                          placeholder={t('org.register.placeholders.orgName')}
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('organizationName')}`}
                        />
                        {renderFieldError('organizationName')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.organizationType', { defaultValue: 'Organization Type' })} *
                        </label>
                        <select
                          value={orgForm.organizationType}
                          onChange={(e) => handleOrgFieldChange('organizationType', e.target.value)}
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('organizationType')}`}
                        >
                          <option value="">
                            {t('org.register.placeholders.selectOrgType', { defaultValue: 'Select organization type' })}
                          </option>
                          {ORGANIZATION_TYPES.map((typeOption) => (
                            <option key={typeOption.value} value={typeOption.value}>
                              {t(typeOption.labelKey, { defaultValue: typeOption.value })}
                            </option>
                          ))}
                        </select>
                        {renderFieldError('organizationType')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.industry', { defaultValue: 'Industry / Sector' })} *
                        </label>
                        <div className="relative">
                          <Briefcase className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                          <input
                            type="text"
                            value={orgForm.industry}
                            onChange={(e) => handleOrgFieldChange('industry', e.target.value)}
                            placeholder={t('org.register.placeholders.industry')}
                            className={`w-full pl-9 pr-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('industry')}`}
                          />
                        </div>
                        {renderFieldError('industry')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.organizationSize', { defaultValue: 'Organization Size' })} *
                        </label>
                        <div className="relative">
                          <Users className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                          <select
                            value={orgForm.organizationSize}
                            onChange={(e) => handleOrgFieldChange('organizationSize', e.target.value)}
                            className={`w-full pl-9 pr-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('organizationSize')}`}
                          >
                            <option value="">
                              {t('org.register.placeholders.selectOrgSize', { defaultValue: 'Select employee size' })}
                            </option>
                            {ORGANIZATION_SIZES.map((sizeOption) => (
                              <option key={sizeOption.value} value={sizeOption.value}>
                                {t(sizeOption.labelKey, { defaultValue: sizeOption.value })}
                              </option>
                            ))}
                          </select>
                        </div>
                        {renderFieldError('organizationSize')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.registrationNumber', {
                            defaultValue: 'Organization Registration Number (where applicable)',
                          })}
                        </label>
                        <input
                          type="text"
                          value={orgForm.registrationNumber}
                          onChange={(e) => handleOrgFieldChange('registrationNumber', e.target.value)}
                          placeholder={t('org.register.placeholders.registrationNumber')}
                          className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500"
                        />
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.taxId', {
                            defaultValue: 'GSTIN / Tax Identification Number (where applicable)',
                          })}
                        </label>
                        <input
                          type="text"
                          value={orgForm.taxId}
                          onChange={(e) => handleOrgFieldChange('taxId', e.target.value)}
                          placeholder="29ABCDE1234F1Z5"
                          className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500"
                        />
                      </div>

                      <div className="sm:col-span-2">
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.website', { defaultValue: 'Official Website (Optional)' })}
                        </label>
                        <div className="relative">
                          <Globe className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                          <input
                            type="url"
                            value={orgForm.website}
                            onChange={(e) => handleOrgFieldChange('website', e.target.value)}
                            placeholder="https://www.acme-eco.com"
                            className={`w-full pl-9 pr-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('website')}`}
                          />
                        </div>
                        {renderFieldError('website')}
                      </div>
                    </div>
                  </div>
                )}

                {/* STEP 2: Contact Information */}
                {orgStep === 2 && (
                  <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-5 sm:p-6 space-y-4">
                    <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
                      <div className="w-8 h-8 rounded-lg bg-emerald-50 border border-emerald-200 flex items-center justify-center text-emerald-700">
                        <Phone className="w-4 h-4" />
                      </div>
                      <div>
                        <h3 className="text-sm font-bold text-slate-900">
                          {t('org.register.sections.contactInfo', { defaultValue: 'B. Contact Information' })}
                        </h3>
                        <p className="text-xs text-slate-500">
                          {t('org.register.sections.contactInfoSub', {
                            defaultValue: 'Authorized representative responsible for organization onboarding',
                          })}
                        </p>
                      </div>
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.contactPersonName', { defaultValue: 'Authorized Contact Person Name' })} *
                        </label>
                        <input
                          type="text"
                          value={orgForm.contactPersonName}
                          onChange={(e) => handleOrgFieldChange('contactPersonName', e.target.value)}
                          placeholder={t('org.register.placeholders.contactPersonName')}
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('contactPersonName')}`}
                        />
                        {renderFieldError('contactPersonName')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.designation', { defaultValue: 'Designation / Job Title' })} *
                        </label>
                        <input
                          type="text"
                          value={orgForm.contactPersonDesignation}
                          onChange={(e) => handleOrgFieldChange('contactPersonDesignation', e.target.value)}
                          placeholder={t('org.register.placeholders.designation')}
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('contactPersonDesignation')}`}
                        />
                        {renderFieldError('contactPersonDesignation')}
                      </div>

                      <div className="sm:col-span-2">
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.officialEmail', { defaultValue: 'Official Organization Email' })} *
                        </label>
                        <div className="relative">
                          <Mail className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                          <input
                            type="email"
                            value={orgForm.email}
                            onChange={(e) => handleOrgFieldChange('email', e.target.value)}
                            placeholder={t('org.profile.placeholders.contactEmail')}
                            className={`w-full pl-9 pr-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('email')}`}
                          />
                        </div>
                        {renderFieldError('email')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.mobileNumber', { defaultValue: 'Mobile Number (with country code)' })} *
                        </label>
                        <input
                          type="tel"
                          value={orgForm.contactPhone}
                          onChange={(e) => handleOrgFieldChange('contactPhone', e.target.value)}
                          placeholder="+91 98765 43210"
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('contactPhone')}`}
                        />
                        {renderFieldError('contactPhone')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.alternatePhone', { defaultValue: 'Alternate Contact Number (Optional)' })}
                        </label>
                        <input
                          type="tel"
                          value={orgForm.alternateContactPhone}
                          onChange={(e) => handleOrgFieldChange('alternateContactPhone', e.target.value)}
                          placeholder="+91 44 2345 6789"
                          className="w-full px-3.5 py-2.5 bg-white border border-slate-300 rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 focus:ring-emerald-500 focus:border-emerald-500"
                        />
                      </div>
                    </div>
                  </div>
                )}

                {/* STEP 3: Organization Address */}
                {orgStep === 3 && (
                  <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-5 sm:p-6 space-y-4">
                    <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
                      <div className="w-8 h-8 rounded-lg bg-emerald-50 border border-emerald-200 flex items-center justify-center text-emerald-700">
                        <MapPin className="w-4 h-4" />
                      </div>
                      <div>
                        <h3 className="text-sm font-bold text-slate-900">
                          {t('org.register.sections.addressInfo', { defaultValue: 'C. Organization Address' })}
                        </h3>
                        <p className="text-xs text-slate-500">
                          {t('org.register.sections.addressInfoSub', {
                            defaultValue: 'Registered office location matching your submitted address proof',
                          })}
                        </p>
                      </div>
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.country', { defaultValue: 'Country' })} *
                        </label>
                        <input
                          type="text"
                          value={orgForm.country}
                          onChange={(e) => handleOrgFieldChange('country', e.target.value)}
                          placeholder={t('org.register.placeholders.country')}
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('country')}`}
                        />
                        {renderFieldError('country')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.stateProvince', { defaultValue: 'State / Province' })} *
                        </label>
                        <input
                          type="text"
                          value={orgForm.stateProvince}
                          onChange={(e) => handleOrgFieldChange('stateProvince', e.target.value)}
                          placeholder={t('org.register.placeholders.stateProvince')}
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('stateProvince')}`}
                        />
                        {renderFieldError('stateProvince')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.city', { defaultValue: 'City' })} *
                        </label>
                        <input
                          type="text"
                          value={orgForm.city}
                          onChange={(e) => handleOrgFieldChange('city', e.target.value)}
                          placeholder={t('org.register.placeholders.city')}
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('city')}`}
                        />
                        {renderFieldError('city')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.postalCode', { defaultValue: 'Postal Code' })} *
                        </label>
                        <input
                          type="text"
                          value={orgForm.postalCode}
                          onChange={(e) => handleOrgFieldChange('postalCode', e.target.value)}
                          placeholder="600001"
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('postalCode')}`}
                        />
                        {renderFieldError('postalCode')}
                      </div>

                      <div className="sm:col-span-2">
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.completeAddress', { defaultValue: 'Complete Office Address' })} *
                        </label>
                        <textarea
                          rows={2}
                          value={orgForm.address}
                          onChange={(e) => handleOrgFieldChange('address', e.target.value)}
                          placeholder={t('org.register.placeholders.address')}
                          className={`w-full px-3.5 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('address')}`}
                        />
                        {renderFieldError('address')}
                      </div>
                    </div>
                  </div>
                )}

                {/* STEP 4: Document Submission */}
                {orgStep === 4 && (
                  <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-5 sm:p-6 space-y-4">
                    <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
                      <div className="w-8 h-8 rounded-lg bg-emerald-50 border border-emerald-200 flex items-center justify-center text-emerald-700">
                        <FileText className="w-4 h-4" />
                      </div>
                      <div>
                        <h3 className="text-sm font-bold text-slate-900">
                          {t('org.register.sections.documents', { defaultValue: 'D. Document Submission' })}
                        </h3>
                        <p className="text-xs text-slate-500">
                          {t('org.register.sections.documentsSub', {
                            defaultValue: 'Upload verification records in PDF, DOC, DOCX, JPG, JPEG, or PNG format (max 5 MB each)',
                          })}
                        </p>
                      </div>
                    </div>

                    <div className="space-y-3.5">
                      {renderSingleDocumentUploader({
                        fieldKey: 'registrationCertificate',
                        title: t('org.register.docs.regCertTitle', {
                          defaultValue: 'Certificate of Incorporation / Organization Registration Certificate',
                        }),
                        subtitle: t('org.register.docs.regCertSub', {
                          defaultValue: 'Official incorporation certificate or government registration document',
                        }),
                        required: true,
                        file: registrationCertificate,
                        onSelect: (e) => handleSingleFileChange('registrationCertificate', setRegistrationCertificate, e),
                        onDropFiles: (files) => applySingleFile('registrationCertificate', setRegistrationCertificate, files),
                        onRemove: () => {
                          setRegistrationCertificate(null);
                          clearFieldError('registrationCertificate');
                        },
                      })}

                      {renderSingleDocumentUploader({
                        fieldKey: 'taxDocument',
                        title: t('org.register.docs.taxDocTitle', {
                          defaultValue: 'GST Certificate / Tax Registration Document',
                        }),
                        subtitle: t('org.register.docs.taxDocSub', {
                          defaultValue: 'GSTIN certificate or tax identification proof (where applicable)',
                        }),
                        required: false,
                        file: taxDocument,
                        onSelect: (e) => handleSingleFileChange('taxDocument', setTaxDocument, e),
                        onDropFiles: (files) => applySingleFile('taxDocument', setTaxDocument, files),
                        onRemove: () => setTaxDocument(null),
                      })}

                      {renderSingleDocumentUploader({
                        fieldKey: 'addressProof',
                        title: t('org.register.docs.addressProofTitle', {
                          defaultValue: 'Organization Address Proof',
                        }),
                        subtitle: t('org.register.docs.addressProofSub', {
                          defaultValue: 'Utility bill, lease agreement, or official address verification document',
                        }),
                        required: true,
                        file: addressProof,
                        onSelect: (e) => handleSingleFileChange('addressProof', setAddressProof, e),
                        onDropFiles: (files) => applySingleFile('addressProof', setAddressProof, files),
                        onRemove: () => {
                          setAddressProof(null);
                          clearFieldError('addressProof');
                        },
                      })}

                      {/* Additional Supporting Documents (Multiple) */}
                      <div
                        {...getDropZoneProps('supportingDocuments', applySupportingFiles)}
                        className={`rounded-xl border p-4 space-y-2.5 transition-all ${
                          dragActiveKey === 'supportingDocuments'
                            ? 'border-emerald-500 bg-emerald-50/80 ring-2 ring-emerald-200'
                            : docErrors.supportingDocuments
                            ? 'border-rose-300 bg-rose-50/40'
                            : 'border-slate-200 bg-slate-50/70'
                        }`}
                      >
                        <div className="flex items-start justify-between gap-2">
                          <div>
                            <p className="text-xs font-bold text-slate-800 flex items-center gap-1.5">
                              <FileText className="w-4 h-4 text-emerald-600 flex-shrink-0" />
                              <span>
                                {t('org.register.docs.supportingTitle', {
                                  defaultValue: 'Additional Supporting Documents',
                                })}
                              </span>
                              <span className="text-[10px] font-bold uppercase px-1.5 py-0.5 rounded-md bg-slate-200 text-slate-600">
                                {t('common.optional', { defaultValue: 'Optional' })}
                              </span>
                            </p>
                            <p className="text-[11px] text-slate-500 mt-0.5">
                              {t('org.register.docs.supportingSub', {
                                defaultValue: 'Authorization letters, ESG charters, or other verification files (multiple allowed)',
                              })}
                            </p>
                          </div>
                        </div>

                        <input
                          id="org-doc-supporting"
                          type="file"
                          multiple
                          accept={ALLOWED_DOC_ACCEPT}
                          onChange={handleSupportingFilesChange}
                          className="sr-only"
                        />

                        <label
                          htmlFor="org-doc-supporting"
                          className={`flex items-center justify-center gap-2 rounded-lg border border-dashed px-4 py-3 text-xs font-semibold cursor-pointer transition-colors ${
                            dragActiveKey === 'supportingDocuments'
                              ? 'border-emerald-500 bg-emerald-50 text-emerald-800'
                              : 'border-slate-300 bg-white hover:border-emerald-400 hover:bg-emerald-50/40 text-slate-700'
                          }`}
                        >
                          <Upload className="w-4 h-4 text-emerald-600 flex-shrink-0" />
                          <span className="text-center">
                            {dragActiveKey === 'supportingDocuments'
                              ? t('org.register.docs.supportingDropHere', {
                                  defaultValue: 'Drop file(s) here to attach',
                                })
                              : t('org.register.docs.chooseOrDropSupporting', {
                                  defaultValue:
                                    'Drag & drop or add Supporting Documents (PDF, DOC, DOCX, JPG, JPEG, PNG • max 5 MB each)',
                                })}
                          </span>
                        </label>

                        {supportingDocuments.length > 0 && (
                          <div className="space-y-2 pt-1">
                            {supportingDocuments.map((file, idx) => (
                              <div
                                key={`${file.name}-${idx}`}
                                className="flex items-center justify-between gap-2 rounded-lg bg-white border border-emerald-200 px-3 py-2"
                              >
                                <div className="min-w-0 flex items-center gap-2">
                                  <CheckCircle2 className="w-4 h-4 text-emerald-600 flex-shrink-0" />
                                  <div className="min-w-0">
                                    <p className="text-xs font-semibold text-slate-800 truncate">{file.name}</p>
                                    <p className="text-[11px] text-emerald-700 font-medium">
                                      {formatFileSize(file.size)} • {t('org.register.docs.readyToUpload', { defaultValue: 'Ready to submit' })}
                                    </p>
                                  </div>
                                </div>
                                <button
                                  type="button"
                                  onClick={() =>
                                    setSupportingDocuments((prev) => prev.filter((_, i) => i !== idx))
                                  }
                                  className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-rose-200 bg-rose-50 hover:bg-rose-100 text-xs font-semibold text-rose-700"
                                >
                                  <Trash2 className="w-3.5 h-3.5" />
                                  <span>{t('org.register.docs.remove', { defaultValue: 'Remove' })}</span>
                                </button>
                              </div>
                            ))}
                          </div>
                        )}

                        {docErrors.supportingDocuments && (
                          <p className="text-xs text-rose-600 font-medium flex items-center gap-1">
                            <AlertCircle className="w-3.5 h-3.5 flex-shrink-0" />
                            <span>{docErrors.supportingDocuments}</span>
                          </p>
                        )}
                      </div>
                    </div>
                  </div>
                )}

                {/* STEP 5: Account Security */}
                {orgStep === 5 && (
                  <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-5 sm:p-6 space-y-4">
                    <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
                      <div className="w-8 h-8 rounded-lg bg-emerald-50 border border-emerald-200 flex items-center justify-center text-emerald-700">
                        <Lock className="w-4 h-4" />
                      </div>
                      <div>
                        <h3 className="text-sm font-bold text-slate-900">
                          {t('org.register.sections.passwordSection', { defaultValue: 'E. Account Security' })}
                        </h3>
                        <p className="text-xs text-slate-500">
                          {t('org.register.sections.passwordSectionSub', {
                            defaultValue: 'Create a strong password (minimum 8 characters) for organization sign-in after approval',
                          })}
                        </p>
                      </div>
                    </div>

                    <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('auth.password', { defaultValue: 'Password' })} *
                        </label>
                        <div className="relative">
                          <Lock className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                          <input
                            type={showOrgPassword ? 'text' : 'password'}
                            value={orgForm.password}
                            onChange={(e) => handleOrgFieldChange('password', e.target.value)}
                            placeholder="••••••••"
                            className={`w-full pl-9 pr-10 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('password')}`}
                          />
                          <button
                            type="button"
                            onClick={() => setShowOrgPassword((v) => !v)}
                            aria-label={showOrgPassword ? t('auth.hidePassword') : t('auth.showPassword')}
                            className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                          >
                            {showOrgPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                          </button>
                        </div>
                        {renderFieldError('password')}
                      </div>

                      <div>
                        <label className="block text-xs font-bold uppercase tracking-wider text-slate-700 mb-1.5">
                          {t('org.register.fields.confirmPassword', { defaultValue: 'Confirm Password' })} *
                        </label>
                        <div className="relative">
                          <Lock className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                          <input
                            type={showOrgConfirmPassword ? 'text' : 'password'}
                            value={orgForm.confirmPassword}
                            onChange={(e) => handleOrgFieldChange('confirmPassword', e.target.value)}
                            placeholder={t('auth.passwordPlaceholder')}
                            className={`w-full pl-9 pr-10 py-2.5 bg-white border rounded-xl text-sm font-medium text-slate-800 focus:outline-none focus:ring-2 ${inputBorderClass('confirmPassword')}`}
                          />
                          <button
                            type="button"
                            onClick={() => setShowOrgConfirmPassword((v) => !v)}
                            aria-label={showOrgConfirmPassword ? t('auth.hidePassword') : t('auth.showPassword')}
                            className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400 hover:text-slate-600"
                          >
                            {showOrgConfirmPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                          </button>
                        </div>
                        {renderFieldError('confirmPassword')}
                      </div>
                    </div>
                  </div>
                )}

                {/* STEP 6: Verification Consent */}
                {orgStep === 6 && (
                  <div className="space-y-4">
                    {/* Compact Application Review Summary */}
                    <div className="bg-white rounded-2xl border border-slate-200/90 shadow-sm p-5 sm:p-6 space-y-3">
                      <div className="flex items-center gap-2 border-b border-slate-100 pb-3">
                        <div className="w-8 h-8 rounded-lg bg-emerald-50 border border-emerald-200 flex items-center justify-center text-emerald-700">
                          <Info className="w-4 h-4" />
                        </div>
                        <div>
                          <h3 className="text-sm font-bold text-slate-900">
                            {t('org.register.wizard.reviewReminderTitle', {
                              defaultValue: 'Application Review Reminder',
                            })}
                          </h3>
                          <p className="text-xs text-slate-500">
                            {t('org.register.wizard.summaryLabel', { defaultValue: 'Application Summary' })}
                          </p>
                        </div>
                      </div>

                      <p className="text-xs sm:text-sm text-slate-600 leading-relaxed">
                        {t('org.register.wizard.reviewReminderDesc', {
                          defaultValue:
                            'Please ensure all entered organization details and uploaded verification documents are accurate. Our administration team will review your application within 24 hours and notify you via email once approved.',
                        })}
                      </p>

                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-2 text-xs">
                        <div className="p-3 rounded-xl bg-slate-50 border border-slate-200/80">
                          <p className="text-slate-500 font-semibold uppercase tracking-wider text-[10px]">
                            {t('org.register.fields.legalName', { defaultValue: 'Legal Organization Name' })}
                          </p>
                          <p className="font-bold text-slate-900 mt-0.5 truncate">{orgForm.legalOrganizationName}</p>
                        </div>
                        <div className="p-3 rounded-xl bg-slate-50 border border-slate-200/80">
                          <p className="text-slate-500 font-semibold uppercase tracking-wider text-[10px]">
                            {t('org.register.fields.officialEmail', { defaultValue: 'Official Organization Email' })}
                          </p>
                          <p className="font-bold text-slate-900 mt-0.5 truncate">{orgForm.email}</p>
                        </div>
                        <div className="p-3 rounded-xl bg-slate-50 border border-slate-200/80">
                          <p className="text-slate-500 font-semibold uppercase tracking-wider text-[10px]">
                            {t('org.register.fields.contactPersonName', { defaultValue: 'Authorized Contact Person Name' })}
                          </p>
                          <p className="font-bold text-slate-900 mt-0.5 truncate">{orgForm.contactPersonName}</p>
                        </div>
                        <div className="p-3 rounded-xl bg-emerald-50/70 border border-emerald-200">
                          <p className="text-emerald-800 font-semibold uppercase tracking-wider text-[10px]">
                            {t('org.register.wizard.steps.documents', { defaultValue: 'Documents' })}
                          </p>
                          <p className="font-bold text-emerald-900 mt-0.5">
                            {t('org.register.wizard.documentsAttached', {
                              count: totalUploadedDocumentsCount,
                              defaultValue: `${totalUploadedDocumentsCount} document(s) attached`,
                            })}
                          </p>
                        </div>
                      </div>
                    </div>

                    {/* Verification Consent Checkbox */}
                    <div
                      className={`rounded-2xl border p-5 space-y-3 ${
                        fieldErrors.consentAccepted
                          ? 'bg-rose-50/60 border-rose-300'
                          : 'bg-emerald-50/70 border-emerald-200'
                      }`}
                    >
                      <h3 className="text-xs font-bold uppercase tracking-wider text-emerald-900">
                        {t('org.register.sections.consent', { defaultValue: 'F. Verification Consent' })}
                      </h3>
                      <label className="flex items-start gap-3 cursor-pointer">
                        <input
                          type="checkbox"
                          checked={orgForm.consentAccepted}
                          onChange={(e) => handleOrgFieldChange('consentAccepted', e.target.checked)}
                          className="mt-1 h-4 w-4 rounded border-emerald-400 text-emerald-600 focus:ring-emerald-500"
                        />
                        <span className="text-xs sm:text-sm text-slate-700 leading-relaxed font-medium">
                          {t('org.register.consentText', {
                            defaultValue:
                              'I confirm that the information and documents submitted are accurate and belong to this organization. I authorize Carbon Tracker to review these details for account verification.',
                          })}
                        </span>
                      </label>
                      {renderFieldError('consentAccepted')}
                    </div>
                  </div>
                )}

                {/* Wizard Navigation Footer */}
                <div className="flex flex-col-reverse sm:flex-row sm:items-center justify-between gap-3 pt-1">
                  {orgStep > 1 ? (
                    <Button
                      type="button"
                      variant="outline"
                      size="lg"
                      onClick={handlePreviousStep}
                      disabled={isSubmitting}
                      className="w-full sm:w-auto"
                    >
                      <ArrowLeft className="w-4 h-4 mr-1" />
                      <span>{t('org.register.wizard.actions.previous', { defaultValue: 'Previous' })}</span>
                    </Button>
                  ) : (
                    <div className="hidden sm:block" />
                  )}

                  {orgStep < 6 ? (
                    <Button
                      type="button"
                      variant="primary"
                      size="lg"
                      onClick={handleNextStep}
                      className="w-full sm:w-auto sm:ml-auto"
                    >
                      <span>{t('org.register.wizard.actions.next', { defaultValue: 'Next' })}</span>
                      <ArrowRight className="w-4 h-4 ml-1" />
                    </Button>
                  ) : (
                    <Button
                      type="submit"
                      variant="primary"
                      size="lg"
                      isLoading={isSubmitting}
                      disabled={isSubmitting}
                      className="w-full sm:w-auto sm:ml-auto"
                    >
                      <span>
                        {t('org.register.submitApplication', {
                          defaultValue: 'Submit Organization Application for Verification',
                        })}
                      </span>
                      <ArrowRight className="w-4 h-4 ml-1" />
                    </Button>
                  )}
                </div>
              </form>
            </div>
          )}

          {/* Link to Login */}
          <div className="text-center pt-2">
            <p className="text-sm text-slate-600">
              {t('auth.haveAccount')}{' '}
              <Link
                to={accountMode === 'organization' ? '/login?mode=organization' : '/login'}
                className="font-bold text-emerald-700 hover:text-emerald-800 hover:underline"
              >
                {t('auth.signInNow')}
              </Link>
            </p>
          </div>
        </div>
      </div>

      {/* Right Column: Hero graphic */}
      <div className="hidden lg:flex flex-1 relative bg-gradient-to-br from-forest-950 via-emerald-950 to-forest-900 text-white p-12 flex-col justify-between overflow-hidden">
        <div className="absolute top-1/3 left-1/3 w-80 h-80 bg-teal-500/20 rounded-full blur-3xl pointer-events-none" />

        <div className="relative z-10 flex items-center gap-2 px-3 py-1.5 rounded-full bg-emerald-900/60 border border-emerald-700/50 text-emerald-300 text-xs font-semibold backdrop-blur-md w-fit">
          <ShieldCheck className="w-4 h-4 text-emerald-400" />
          <span>{t('auth.regFooter')}</span>
        </div>

        <div className="relative z-10 space-y-5 max-w-lg">
          <h2 className="text-3xl font-extrabold text-white leading-tight">
            {t('landing.heroTitle')}
          </h2>
          <div className="space-y-3 text-sm text-emerald-200/80">
            <div className="flex items-start gap-3">
              <CheckCircle2 className="w-5 h-5 text-emerald-400 flex-shrink-0 mt-0.5" />
              <span>{t('auth.regFeature1')}</span>
            </div>
            <div className="flex items-start gap-3">
              <CheckCircle2 className="w-5 h-5 text-emerald-400 flex-shrink-0 mt-0.5" />
              <span>{t('auth.regFeature2')}</span>
            </div>
            <div className="flex items-start gap-3">
              <CheckCircle2 className="w-5 h-5 text-emerald-400 flex-shrink-0 mt-0.5" />
              <span>{t('auth.regFeature3')}</span>
            </div>
          </div>
        </div>

        <div className="relative z-10 text-xs text-emerald-300/60">
          {t('auth.secureApiReady')}
        </div>
      </div>

      {/* Organization Application Submitted Success Modal */}
      <Modal
        isOpen={showSuccessModal}
        onClose={() => setShowSuccessModal(false)}
        title={t('org.register.successModal.title', {
          defaultValue: 'Application Submitted Successfully!',
        })}
        maxWidth="max-w-md"
        footer={
          <Button
            type="button"
            variant="primary"
            onClick={() => setShowSuccessModal(false)}
          >
            {t('org.register.successModal.button', { defaultValue: 'Got It' })}
          </Button>
        }
      >
        <div className="space-y-4">
          <div className="w-12 h-12 rounded-2xl bg-emerald-50 border border-emerald-200 flex items-center justify-center text-emerald-600">
            <CheckCircle2 className="w-7 h-7" />
          </div>
          <p className="text-sm text-slate-700 leading-relaxed">
            {t('org.register.successModal.message', {
              defaultValue:
                'Your organization details and supporting documents have been submitted successfully. Our administration team will review your application within 24 hours. Once your organization is verified and approved, you will receive an email notification and can log in to Carbon Tracker.',
            })}
          </p>
        </div>
      </Modal>
    </div>
  );
};

export default RegisterPage;
