import { api, getToken, setToken } from './api.js';
import { state, toast, applyTheme } from './state.js';
import { renderNavbar } from './components/navbar.js';
import { renderSidebars } from './components/sidebars.js';
import { renderFeed } from './components/feed.js';
import { renderVideosView } from './components/videos.js';
import { renderLibraryView } from './components/library.js';
import { renderExamsView, launchExam } from './components/exams.js';
import { renderTeacherStudio } from './components/teacherStudio.js';
import { showAuthModal, showTopUpModal, showEditProfileModal } from './components/authModal.js';

applyTheme(state.theme);

const actions = {
  toggleTheme() {
    const next = state.theme === 'dark' ? 'light' : 'dark';
    applyTheme(next);
    renderNavbar(actions);
    toast(next === 'dark' ? 'Dark mode enabled' : 'Light mode enabled');
  },
  async goHomeAndRefresh() {
    state.activeTab = 'feed';
    window.scrollTo({ top: 0, behavior: 'smooth' });
    await actions.refreshAll();
    toast('Content refreshed!', 'success');
  },
  async switchTab(tab) {
    state.activeTab = tab;
    await actions.refreshAll();
  },
  async setSubject(subj) {
    state.subjectFilter = subj;
    await actions.refreshAll();
  },
  async setSearch(q) {
    state.searchQuery = q;
    await actions.refreshAll();
  },
  openAuthModal(mode = 'login') {
    showAuthModal(mode, () => actions.refreshAll());
  },
  openTopUpModal() {
    if (!state.user) return actions.openAuthModal('login');
    showTopUpModal(() => actions.refreshAll());
  },
  openEditProfileModal() {
    if (!state.user) return actions.openAuthModal('login');
    showEditProfileModal(() => actions.refreshAll());
  },
  async quickDemoLogin(email, pw) {
    try {
      const res = await api.login(email, pw);
      setToken(res.token);
      state.user = res.user;
      toast(`Signed in as ${res.user.name}`, 'success');
      await actions.refreshAll();
    } catch (err) {
      toast(err.message, 'error');
    }
  },
  async logout() {
    setToken('');
    state.user = null;
    state.teacherDashboard = null;
    state.myAttempts = [];
    toast('Signed out.');
    await actions.refreshAll();
  },
  async startExam(examId) {
    state.activeTab = 'exams';
    await actions.refreshAll();
    const main = document.getElementById('main-content');
    await launchExam(examId, main, actions);
  },
  async refreshUserSilently() {
    if (!getToken()) return;
    try {
      const me = await api.me();
      state.user = me.user;
      renderNavbar(actions);
      renderSidebars(actions);
    } catch {
      // ignore
    }
  },
  async refreshFeedOnly() {
    const postType = state.activeTab === 'solving' ? 'solving_video' : 'all';
    const res = await api.listPosts({
      subject: state.subjectFilter,
      postType,
      search: state.searchQuery
    });
    state.posts = res.posts;
    actions.renderCurrentView();
  },
  async refreshAll() {
    if (getToken()) {
      try {
        const me = await api.me();
        state.user = me.user;
      } catch {
        setToken('');
        state.user = null;
      }
    }

    const postType = state.activeTab === 'solving' ? 'solving_video' : 'all';
    const [postsRes, examsRes, teachersRes, libRes] = await Promise.all([
      api.listPosts({ subject: state.subjectFilter, postType, search: state.searchQuery }),
      api.listExams(state.subjectFilter),
      api.getTeachers(),
      api.listLibrary({ kind: 'all', subject: state.subjectFilter, search: state.searchQuery })
    ]);

    state.posts = postsRes.posts;
    state.exams = examsRes.exams;
    state.teachers = teachersRes.teachers;
    state.libraryItems = libRes.items;

    if (state.user) {
      try {
        const att = await api.myAttempts();
        state.myAttempts = att.attempts || [];
      } catch {
        state.myAttempts = [];
      }
      if (state.user.role === 'teacher') {
        try {
          state.teacherDashboard = await api.teacherDashboard();
        } catch {
          state.teacherDashboard = null;
        }
      }
    }

    actions.renderCurrentView();
  },
  renderCurrentView() {
    renderNavbar(actions);
    renderSidebars(actions);
    const main = document.getElementById('main-content');

    switch (state.activeTab) {
      case 'videos':
        renderVideosView(main, actions);
        break;
      case 'solving':
        renderFeed(main, actions, 'solving');
        break;
      case 'exams':
        renderExamsView(main, actions);
        break;
      case 'library':
        renderLibraryView(main, actions);
        break;
      case 'studio':
        renderTeacherStudio(main, actions);
        break;
      case 'feed':
      default:
        renderFeed(main, actions, 'feed');
        break;
    }
  }
};

function setupPullToRefresh() {
  const indicator = document.createElement('div');
  indicator.className = 'ptr-indicator';
  indicator.innerHTML = `<span class="ptr-icon">↓</span><span class="ptr-text">Pull down to refresh</span>`;
  document.body.appendChild(indicator);

  const iconEl = indicator.querySelector('.ptr-icon');
  const textEl = indicator.querySelector('.ptr-text');

  let startY = null;
  let pulling = false;
  let pullDistance = 0;
  let refreshing = false;
  const THRESHOLD = 75;

  function canStartPull(target) {
    if (refreshing || window.scrollY > 2) return false;
    if (document.getElementById('modal-root')?.children.length > 0) return false;
    if (target && target.closest('input, textarea, select, button, a, video')) return false;
    return true;
  }

  function updateIndicator(dist) {
    const clamped = Math.min(dist, 120);
    const offset = Math.round(clamped * 0.65);
    indicator.classList.add('visible');
    indicator.style.transform = `translate(-50%, ${offset}px)`;
    if (dist >= THRESHOLD) {
      iconEl.textContent = '↻';
      iconEl.classList.remove('ptr-spinner');
      textEl.textContent = 'Release to refresh';
    } else {
      iconEl.textContent = '↓';
      iconEl.classList.remove('ptr-spinner');
      textEl.textContent = 'Pull down to refresh';
    }
  }

  async function finishPull() {
    if (!pulling) return;
    pulling = false;
    const triggered = pullDistance >= THRESHOLD;
    pullDistance = 0;
    startY = null;

    if (triggered && !refreshing) {
      refreshing = true;
      iconEl.textContent = '⟳';
      iconEl.classList.add('ptr-spinner');
      textEl.textContent = 'Refreshing...';
      indicator.style.transform = 'translate(-50%, 16px)';
      try {
        await actions.refreshAll();
        toast('Content refreshed!', 'success');
      } finally {
        refreshing = false;
        indicator.classList.remove('visible');
        indicator.style.transform = 'translate(-50%, -120%)';
        iconEl.classList.remove('ptr-spinner');
      }
    } else {
      indicator.classList.remove('visible');
      indicator.style.transform = 'translate(-50%, -120%)';
    }
  }

  // Touch swipe from top to bottom
  window.addEventListener('touchstart', (e) => {
    if (e.touches.length === 1 && canStartPull(e.target)) {
      startY = e.touches[0].clientY;
      pulling = true;
      pullDistance = 0;
    }
  }, { passive: true });

  window.addEventListener('touchmove', (e) => {
    if (!pulling || startY === null) return;
    const dy = e.touches[0].clientY - startY;
    if (dy > 12 && window.scrollY <= 0) {
      pullDistance = dy;
      updateIndicator(dy);
    } else if (dy <= 0) {
      pullDistance = 0;
      indicator.classList.remove('visible');
    }
  }, { passive: true });

  window.addEventListener('touchend', finishPull, { passive: true });
  window.addEventListener('touchcancel', finishPull, { passive: true });

  // Mouse drag downward from top (for desktop / laptop trackpad drag)
  window.addEventListener('mousedown', (e) => {
    if (e.button === 0 && canStartPull(e.target)) {
      startY = e.clientY;
      pulling = true;
      pullDistance = 0;
    }
  });

  window.addEventListener('mousemove', (e) => {
    if (!pulling || startY === null) return;
    const dy = e.clientY - startY;
    if (dy > 16 && window.scrollY <= 0) {
      pullDistance = dy;
      updateIndicator(dy);
    }
  });

  window.addEventListener('mouseup', finishPull);
}

setupPullToRefresh();
actions.refreshAll();
