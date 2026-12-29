import React, { useEffect, useState } from 'react';
import { Building2 } from 'lucide-react';
import organizationService from '../../services/organizationService';

const SIZE_CLASSES = {
  sm: 'h-9 w-9 rounded-xl',
  md: 'h-11 w-11 rounded-xl',
  lg: 'h-20 w-20 rounded-2xl',
  xl: 'h-24 w-24 rounded-2xl',
};

const ICON_SIZES = {
  sm: 'h-5 w-5',
  md: 'h-5 w-5',
  lg: 'h-9 w-9',
  xl: 'h-10 w-10',
};

const OrganizationLogo = ({
  hasLogo = false,
  logoUrl = null,
  previewUrl = null,
  fetcher = null,
  organizationName = 'Organization',
  size = 'md',
  dark = false,
  className = '',
}) => {
  const [objectUrl, setObjectUrl] = useState(null);
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    let active = true;
    let createdUrl = null;

    if (previewUrl) {
      setFailed(false);
      setObjectUrl(null);
      return undefined;
    }

    if (!hasLogo && !logoUrl) {
      setFailed(false);
      setObjectUrl(null);
      return undefined;
    }

    const loadLogo = async () => {
      try {
        setFailed(false);
        const blob = fetcher
          ? await fetcher()
          : await organizationService.fetchLogoBlob();
        if (!active) return;
        createdUrl = URL.createObjectURL(blob);
        setObjectUrl(createdUrl);
      } catch {
        if (!active) return;
        setFailed(true);
        setObjectUrl(null);
      }
    };

    loadLogo();

    return () => {
      active = false;
      if (createdUrl) {
        URL.revokeObjectURL(createdUrl);
      }
    };
  }, [hasLogo, logoUrl, previewUrl, fetcher]);

  const srcToRender = previewUrl || (!failed ? objectUrl : null);
  const boxClass = SIZE_CLASSES[size] || SIZE_CLASSES.md;
  const iconClass = ICON_SIZES[size] || ICON_SIZES.md;

  if (srcToRender) {
    return (
      <div
        className={`${boxClass} flex-shrink-0 overflow-hidden border ${
          dark ? 'border-emerald-700/60 bg-emerald-950/60' : 'border-emerald-200 bg-white'
        } shadow-sm ${className}`}
      >
        <img
          src={srcToRender}
          alt={organizationName || 'Organization logo'}
          className="h-full w-full object-cover"
          onError={() => setFailed(true)}
        />
      </div>
    );
  }

  return (
    <div
      className={`${boxClass} flex flex-shrink-0 items-center justify-center ${
        dark
          ? 'bg-emerald-700/90 text-white border border-emerald-600/40'
          : 'bg-emerald-50 text-emerald-700 border border-emerald-200'
      } ${className}`}
    >
      <Building2 className={iconClass} />
    </div>
  );
};

export default OrganizationLogo;
