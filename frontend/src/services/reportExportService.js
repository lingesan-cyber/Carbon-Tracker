import api from './api';

const XLSX_MIME = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';

const parseBlobError = async (error) => {
  const data = error?.response?.data;
  if (data instanceof Blob) {
    try {
      const text = await data.text();
      const parsed = JSON.parse(text);
      if (parsed?.message) return parsed.message;
    } catch {
      // fall through to default message
    }
  }
  return error?.response?.data?.message || error?.message || 'Unable to generate Excel report.';
};

const extractFilename = (contentDisposition, fallback) => {
  if (!contentDisposition) return fallback;
  const match = /filename\*?=(?:UTF-8''|")?([^";\n]+)/i.exec(contentDisposition);
  if (match && match[1]) {
    try {
      return decodeURIComponent(match[1].replace(/"/g, '').trim());
    } catch {
      return match[1].replace(/"/g, '').trim();
    }
  }
  return fallback;
};

const triggerDownload = async (url, params, fallbackFilename) => {
  try {
    const cleanParams = {};
    Object.entries(params || {}).forEach(([key, value]) => {
      if (value !== undefined && value !== null && String(value).trim() !== '') {
        cleanParams[key] = value;
      }
    });

    const response = await api.get(url, {
      params: cleanParams,
      responseType: 'blob',
      timeout: 60000,
    });

    const filename = extractFilename(response.headers?.['content-disposition'], fallbackFilename);
    const blob = new Blob([response.data], { type: XLSX_MIME });
    const objectUrl = window.URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    anchor.href = objectUrl;
    anchor.download = filename;
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    setTimeout(() => window.URL.revokeObjectURL(objectUrl), 1000);
    return filename;
  } catch (error) {
    const message = await parseBlobError(error);
    const enriched = new Error(message);
    enriched.status = error?.response?.status;
    throw enriched;
  }
};

export const reportExportService = {
  /** USER: Download authenticated user's own personal report */
  downloadPersonalReport({ from, to, category } = {}) {
    return triggerDownload('/analytics/export', { from, to, category }, 'Personal_Emission_Report.xlsx');
  },

  /** ADMIN: Download a specific user's emission report */
  downloadAdminUserReport(userId, { from, to, category } = {}) {
    return triggerDownload(
      `/admin/analytics/export/user/${userId}`,
      { from, to, category },
      'User_Emission_Report.xlsx'
    );
  },

  /** ADMIN: Download a specific organization's emission report (or single employee within it) */
  downloadAdminOrganizationReport(organizationId, { period = 'MONTHLY', from, to, employeeUserId } = {}) {
    const fallback = employeeUserId ? 'Employee_Emission_Report.xlsx' : 'Organization_Emission_Report.xlsx';
    return triggerDownload(
      `/admin/organizations/${organizationId}/analytics/export`,
      { period, from, to, employeeUserId },
      fallback
    );
  },

  /** ORGANIZATION: Download all employees' emission report for authenticated org */
  downloadOrgAllEmployeesReport({ period = 'MONTHLY', from, to } = {}) {
    return triggerDownload(
      '/org/analytics/export',
      { period, from, to },
      'Organization_Emission_Report.xlsx'
    );
  },

  /** ORGANIZATION: Download a specific employee's emission report (must belong to authenticated org) */
  downloadOrgEmployeeReport(employeeUserId, { period = 'MONTHLY', from, to } = {}) {
    return triggerDownload(
      `/org/analytics/export/employee/${employeeUserId}`,
      { period, from, to },
      'Employee_Emission_Report.xlsx'
    );
  },
};

export default reportExportService;
