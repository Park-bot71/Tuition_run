const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '');
const AUTH_STORAGE_KEY = 'tuition.auth';

export function readStoredAuth() {
  const raw = localStorage.getItem(AUTH_STORAGE_KEY);
  if (!raw) return null;

  try {
    return JSON.parse(raw);
  } catch {
    localStorage.removeItem(AUTH_STORAGE_KEY);
    return null;
  }
}

export function writeStoredAuth(auth) {
  localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify(auth));
}

export function clearStoredAuth() {
  localStorage.removeItem(AUTH_STORAGE_KEY);
}

export async function apiRequest(path, options = {}) {
  const auth = readStoredAuth();
  const headers = new Headers(options.headers);

  if (auth?.accessToken) {
    headers.set('Authorization', `Bearer ${auth.accessToken}`);
  }

  const isFormData = options.body instanceof FormData;
  if (!isFormData && options.body && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }

  let response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      ...options,
      headers
    });
  } catch {
    throw new Error('Unable to reach the server. Check that the backend is running.');
  }

  if (response.status === 204) return null;

  const contentType = response.headers.get('content-type') ?? '';
  const payload = contentType.includes('application/json')
    ? await response.json()
    : await response.text();

  if (!response.ok) {
    const message = payload?.message || payload?.error || 'Request failed';
    const error = new Error(message);
    error.status = response.status;
    error.details = payload?.details ?? [];
    throw error;
  }

  return payload;
}

export function uploadWithProgress(path, formData, onProgress) {
  return new Promise((resolve, reject) => {
    const auth = readStoredAuth();
    const xhr = new XMLHttpRequest();
    xhr.open('POST', `${API_BASE_URL}${path}`, true);

    if (auth?.accessToken) {
      xhr.setRequestHeader('Authorization', `Bearer ${auth.accessToken}`);
    }

    xhr.upload.onprogress = (event) => {
      if (event.lengthComputable && typeof onProgress === 'function') {
        const percent = Math.min(100, Math.round((event.loaded / event.total) * 100));
        onProgress(percent);
      }
    };

    xhr.onload = () => {
      const contentType = xhr.getResponseHeader('content-type') ?? '';
      let payload = xhr.responseText;
      if (contentType.includes('application/json')) {
        try {
          payload = JSON.parse(xhr.responseText);
        } catch {
          payload = { message: 'Invalid response from server' };
        }
      }

      if (xhr.status >= 200 && xhr.status < 300) {
        if (typeof onProgress === 'function') onProgress(100);
        resolve(payload);
        return;
      }

      const error = new Error(payload?.message || payload?.error || `Upload failed (HTTP ${xhr.status})`);
      error.status = xhr.status;
      error.details = payload?.details ?? [];
      reject(error);
    };

    xhr.onerror = () => {
      reject(new Error('Network error during upload. Please verify the backend is reachable and retry.'));
    };

    xhr.onabort = () => {
      reject(new Error('Upload was cancelled.'));
    };

    xhr.send(formData);
  });
}

export const api = {
  login: (body) =>
    apiRequest('/auth/login', {
      method: 'POST',
      body: JSON.stringify(body)
    }),
  me: () => apiRequest('/auth/me'),
  logout: () => apiRequest('/auth/logout', { method: 'POST' }),

  getTeacherDashboardStats: () => apiRequest('/api/teachers/dashboard/stats'),
  getClassStats: (classLevel) =>
    apiRequest(`/api/teachers/dashboard/classes/${encodeURIComponent(classLevel)}/stats`),
  getStudentDashboardSummary: () => apiRequest('/api/students/dashboard/summary'),

  createStudent: (body) =>
    apiRequest('/api/teachers/students', {
      method: 'POST',
      body: JSON.stringify(body)
    }),
  removeStudent: (studentId) =>
    apiRequest(`/api/teachers/students/${studentId}`, { method: 'DELETE' }),
  listClassStudents: (classLevel) =>
    apiRequest(`/api/teachers/students/${classLevel === 'CLASS_10' ? 'class-10' : 'class-9'}`),
  searchStudents: (name) =>
    apiRequest(`/api/teachers/students/search?name=${encodeURIComponent(name)}`),

  listTeacherSubmissions: ({ classLevel, type } = {}) => {
    const params = new URLSearchParams();
    if (classLevel) params.set('classLevel', classLevel);
    if (type) params.set('type', type);
    const query = params.toString();
    return apiRequest(`/api/teachers/submissions${query ? `?${query}` : ''}`);
  },
  listTeacherSubmissionsPaged: ({ classLevel, type, status, page = 0, size = 20 } = {}) => {
    const params = new URLSearchParams();
    if (classLevel) params.set('classLevel', classLevel);
    if (type) params.set('type', type);
    if (status) params.set('status', status);
    params.set('page', String(page));
    params.set('size', String(size));
    return apiRequest(`/api/teachers/submissions/paged?${params.toString()}`);
  },
  getTeacherSubmission: (submissionId) =>
    apiRequest(`/api/teachers/submissions/${submissionId}`),
  addRemark: (submissionId, body) =>
    apiRequest(`/api/teachers/submissions/${submissionId}/remarks`, {
      method: 'POST',
      body: JSON.stringify(body)
    }),
  assignGrade: (submissionId, body) =>
    apiRequest(`/api/teachers/submissions/${submissionId}/grade`, {
      method: 'PATCH',
      body: JSON.stringify(body)
    }),
  markReviewed: (submissionId) =>
    apiRequest(`/api/teachers/submissions/${submissionId}/reviewed`, {
      method: 'PATCH'
    }),
  uploadResponseFile: (submissionId, formData) =>
    apiRequest(`/api/teachers/submissions/${submissionId}/response-files`, {
      method: 'POST',
      body: formData
    }),
  uploadResponseFileWithProgress: (submissionId, formData, onProgress) =>
    uploadWithProgress(`/api/teachers/submissions/${submissionId}/response-files`, formData, onProgress),

  uploadSubmission: (formData) =>
    apiRequest('/api/submissions', {
      method: 'POST',
      body: formData
    }),
  uploadSubmissionWithProgress: (formData, onProgress) =>
    uploadWithProgress('/api/submissions', formData, onProgress),
  listOwnSubmissions: () => apiRequest('/api/submissions/me'),
  getOwnSubmission: (submissionId) => apiRequest(`/api/submissions/${submissionId}`),
  listRecentRemarks: () => apiRequest('/api/students/remarks/recent'),
  listGradedSubmissions: () => apiRequest('/api/students/submissions/graded'),

  getSubmissionDownloadUrl: (submissionId) =>
    apiRequest(`/api/files/submissions/${submissionId}/download-url`),
  getResponseFileDownloadUrl: (responseFileId) =>
    apiRequest(`/api/files/response-files/${responseFileId}/download-url`),

  listNotifications: ({ unreadOnly = false, page = 0, size = 20 } = {}) =>
    apiRequest(`/api/notifications?unreadOnly=${unreadOnly}&page=${page}&size=${size}`),
  getUnreadNotificationCount: () => apiRequest('/api/notifications/unread-count'),
  markNotificationRead: (notificationId) =>
    apiRequest(`/api/notifications/${notificationId}/read`, { method: 'PATCH' }),
  markAllNotificationsRead: () =>
    apiRequest('/api/notifications/read-all', { method: 'PATCH' })
};
