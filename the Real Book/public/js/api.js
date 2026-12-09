const TOKEN_KEY = 'trb_token';

export function getToken() {
  return localStorage.getItem(TOKEN_KEY) || '';
}

export function setToken(token) {
  if (token) localStorage.setItem(TOKEN_KEY, token);
  else localStorage.removeItem(TOKEN_KEY);
}

export function mediaUrlWithToken(baseUrl) {
  const token = getToken();
  if (!token) return baseUrl;
  const sep = baseUrl.includes('?') ? '&' : '?';
  return `${baseUrl}${sep}token=${encodeURIComponent(token)}`;
}

async function request(path, options = {}) {
  const headers = new Headers(options.headers || {});
  const token = getToken();
  if (token) headers.set('Authorization', `Bearer ${token}`);
  if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
    headers.set('Content-Type', 'application/json');
  }
  const res = await fetch(path, { ...options, headers });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export function uploadPostMultipart(formData, onProgress) {
  return new Promise((resolve, reject) => {
    const xhr = new XMLHttpRequest();
    xhr.open('POST', '/api/posts');
    const token = getToken();
    if (token) xhr.setRequestHeader('Authorization', `Bearer ${token}`);
    xhr.upload.onprogress = (e) => {
      if (e.lengthComputable && onProgress) {
        onProgress(Math.round((e.loaded * 100) / e.total));
      }
    };
    xhr.onload = () => {
      try {
        const data = JSON.parse(xhr.responseText || '{}');
        if (xhr.status >= 200 && xhr.status < 300) resolve(data);
        else reject(new Error(data.error || `Upload failed (${xhr.status})`));
      } catch {
        reject(new Error('Invalid server response'));
      }
    };
    xhr.onerror = () => reject(new Error('Network upload error'));
    xhr.send(formData);
  });
}

export const api = {
  me: () => request('/api/auth/me'),
  login: (email, password) => request('/api/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email, password })
  }),
  register: (payload) => request('/api/auth/register', {
    method: 'POST',
    body: payload instanceof FormData ? payload : JSON.stringify(payload)
  }),
  updateProfile: (payload) => request('/api/auth/profile', {
    method: 'PUT',
    body: payload instanceof FormData ? payload : JSON.stringify(payload)
  }),
  topUpWallet: (amount) => request('/api/wallet/topup', {
    method: 'POST',
    body: JSON.stringify({ amount })
  }),
  getTeachers: () => request('/api/teachers'),
  listPosts: ({ subject = 'All', postType = 'all', search = '', parentPostId = '' } = {}) => {
    const qs = new URLSearchParams();
    if (subject && subject !== 'All') qs.set('subject', subject);
    if (postType && postType !== 'all') qs.set('postType', postType);
    if (search) qs.set('search', search);
    if (parentPostId) qs.set('parentPostId', String(parentPostId));
    return request(`/api/posts?${qs.toString()}`);
  },
  createJsonPost: (payload) => request('/api/posts', {
    method: 'POST',
    body: JSON.stringify(payload)
  }),
  toggleLike: (postId) => request(`/api/posts/${postId}/like`, { method: 'POST' }),
  addComment: (postId, content) => request(`/api/posts/${postId}/comments`, {
    method: 'POST',
    body: JSON.stringify({ content })
  }),
  listLibrary: ({ kind = 'all', subject = 'All', search = '' } = {}) => {
    const qs = new URLSearchParams();
    if (kind) qs.set('kind', kind);
    if (subject && subject !== 'All') qs.set('subject', subject);
    if (search) qs.set('search', search);
    return request(`/api/library?${qs.toString()}`);
  },
  recordView: (mediaId) => request(`/api/media/${mediaId}/view`, { method: 'POST' }),
  unlockVideo: (mediaId) => request(`/api/media/${mediaId}/unlock`, { method: 'POST' }),
  listExams: (subject = 'All') => {
    const qs = new URLSearchParams();
    if (subject && subject !== 'All') qs.set('subject', subject);
    return request(`/api/exams?${qs.toString()}`);
  },
  getExam: (examId) => request(`/api/exams/${examId}`),
  createExam: (payload) => request('/api/exams', {
    method: 'POST',
    body: JSON.stringify(payload)
  }),
  submitExam: (examId, answers) => request(`/api/exams/${examId}/submit`, {
    method: 'POST',
    body: JSON.stringify({ answers })
  }),
  myAttempts: () => request('/api/exams/attempts/me'),
  teacherDashboard: () => request('/api/teacher/dashboard'),
  withdrawEarnings: (amount, method) => request('/api/teacher/withdraw', {
    method: 'POST',
    body: JSON.stringify({ amount, method })
  })
};
