const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/$/, '');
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
  } catch (error) {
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

export const api = {
  login: (body) =>
    apiRequest('/auth/login', {
      method: 'POST',
      body: JSON.stringify(body)
    }),
  me: () => apiRequest('/auth/me'),
  logout: () => apiRequest('/auth/logout', { method: 'POST' }),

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

  uploadSubmission: (formData) =>
    apiRequest('/api/submissions', {
      method: 'POST',
      body: formData
    }),
  listOwnSubmissions: () => apiRequest('/api/submissions/me'),
  listRecentRemarks: () => apiRequest('/api/students/remarks/recent'),
  listGradedSubmissions: () => apiRequest('/api/students/submissions/graded')
};
