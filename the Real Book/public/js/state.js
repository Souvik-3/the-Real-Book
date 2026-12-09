export const SUBJECTS = [
  'All',
  'Mathematics',
  'Physics',
  'Computer Science',
  'Chemistry',
  'Biology',
  'English & Literature',
  'Economics'
];

const THEME_KEY = 'trb_theme';

export function getInitialTheme() {
  return localStorage.getItem(THEME_KEY) === 'dark' ? 'dark' : 'light';
}

export function applyTheme(theme) {
  const normalized = theme === 'dark' ? 'dark' : 'light';
  state.theme = normalized;
  localStorage.setItem(THEME_KEY, normalized);
  document.documentElement.setAttribute('data-theme', normalized);
}

export const state = {
  user: null,
  theme: getInitialTheme(),
  activeTab: 'feed', // 'feed' | 'videos' | 'solving' | 'exams' | 'library' | 'studio'
  subjectFilter: 'All',
  searchQuery: '',
  posts: [],
  exams: [],
  teachers: [],
  libraryItems: [],
  teacherDashboard: null,
  myAttempts: [],
  composerOpen: false,
  composerDefaults: { postType: 'discussion', parentPostId: null, parentTitle: '' }
};

export function esc(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

export function initials(name) {
  const parts = String(name || 'U').trim().split(/\s+/);
  return (parts[0]?.[0] || '') + (parts[1]?.[0] || '');
}

export function avatarHtml(person, sizeClass = '', idAttr = '') {
  const name = person?.name || person?.authorName || 'User';
  const color = person?.avatarColor || person?.authorColor || '#1877f2';
  const url = person?.avatarUrl || person?.authorAvatarUrl || '';
  const idPart = idAttr ? `id="${esc(idAttr)}"` : '';
  const cls = ['avatar', sizeClass].filter(Boolean).join(' ');
  if (url) {
    return `<img ${idPart} class="${cls} avatar-img" src="${esc(url)}" alt="${esc(name)}" />`;
  }
  return `<span ${idPart} class="${cls}" style="background:${esc(color)}">${esc(initials(name))}</span>`;
}

export function fmtBytes(bytes) {
  if (!bytes) return '0 B';
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export function fmtMoney(val) {
  return `$${Number(val || 0).toFixed(2)}`;
}

export function fmtDate(iso) {
  if (!iso) return '';
  try {
    return new Date(iso).toLocaleString(undefined, {
      month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit'
    });
  } catch {
    return iso;
  }
}

export function toast(message, type = 'info') {
  const root = document.getElementById('toast-root');
  if (!root) return;
  const el = document.createElement('div');
  el.className = `toast ${type}`;
  el.textContent = message;
  root.appendChild(el);
  setTimeout(() => {
    el.remove();
  }, 3400);
}
