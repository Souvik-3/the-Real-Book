import { state, esc, avatarHtml, fmtMoney } from '../state.js';

export function renderNavbar(actions) {
  const el = document.getElementById('navbar');
  const u = state.user;

  const tabs = [
    { id: 'feed', label: 'Home', icon: '🏠' },
    { id: 'videos', label: 'Videos', icon: '🎬' },
    { id: 'solving', label: 'Solving Hub', icon: '💡' },
    { id: 'exams', label: 'Exams', icon: '📝' },
    { id: 'library', label: 'PDFs & Downloads', icon: '📚' }
  ];
  if (!u || u.role === 'teacher') {
    tabs.push({ id: 'studio', label: 'Teacher Studio', icon: '💰' });
  }

  const isDark = state.theme === 'dark';

  el.innerHTML = `
    <div class="navbar">
      <div class="nav-left">
        <button class="brand-btn" id="btn-brand-home" title="Go Home & Refresh">
          <span class="brand-logo">rb</span>
          <span>
            <span class="brand-title">The Real Book</span>
            <span class="brand-sub">Education Only</span>
          </span>
        </button>
        <div class="search-box">
          <span class="search-icon">🔍</span>
          <input id="global-search" type="search" placeholder="Search lessons, PDFs, exams..." value="${esc(state.searchQuery)}" />
        </div>
      </div>

      <nav class="nav-tabs" aria-label="Primary Navigation">
        ${tabs.map(t => `
          <button class="nav-tab ${state.activeTab === t.id ? 'active' : ''}" data-nav="${t.id}">
            <span>${t.icon}</span>
            <span>${t.label}</span>
          </button>
        `).join('')}
      </nav>

      <div class="nav-right">
        <button class="theme-toggle-btn" id="btn-toggle-theme" title="Switch Light / Dark mode">
          ${isDark ? '☀️ Light' : '🌙 Dark'}
        </button>
        ${u ? `
          <button class="pill-metric wallet" id="btn-topup" title="EduCredits Wallet (click to top up)">
            💳 ${fmtMoney(u.walletBalance)}
          </button>
          ${u.role === 'teacher' ? `
            <button class="pill-metric earnings" data-nav="studio" title="Teacher Earnings Studio">
              💵 ${fmtMoney(u.earningsBalance)}
            </button>
          ` : ''}
          <div style="display:flex;align-items:center;gap:6px;padding-left:4px;">
            <button id="btn-edit-profile-nav" title="Edit Profile" style="display:flex;align-items:center;gap:7px;background:none;border:none;color:inherit;padding:3px 6px;border-radius:8px;">
              ${avatarHtml(u)}
              <span style="line-height:1.15;text-align:left;">
                <span style="display:block;font-size:13px;font-weight:700;">${esc(u.name)}</span>
                <span class="badge ${u.role === 'teacher' ? 'badge-teacher' : 'badge-student'}" style="font-size:9.5px;">${esc(u.role)}</span>
              </span>
            </button>
            <button class="btn btn-secondary btn-sm" id="btn-logout">Logout</button>
          </div>
        ` : `
          <button class="btn btn-secondary btn-sm" id="btn-open-login">Sign In</button>
          <button class="btn btn-primary btn-sm" id="btn-open-register">Create Account</button>
        `}
      </div>
    </div>
  `;

  el.querySelector('#btn-brand-home')?.addEventListener('click', () => actions.goHomeAndRefresh());

  el.querySelectorAll('[data-nav]').forEach(btn => {
    btn.addEventListener('click', () => {
      if (btn.dataset.nav === 'feed') {
        actions.goHomeAndRefresh();
      } else {
        actions.switchTab(btn.dataset.nav);
      }
    });
  });

  const searchInput = el.querySelector('#global-search');
  if (searchInput) {
    let timer;
    searchInput.addEventListener('input', (e) => {
      clearTimeout(timer);
      timer = setTimeout(() => actions.setSearch(e.target.value), 250);
    });
  }

  el.querySelector('#btn-toggle-theme')?.addEventListener('click', () => actions.toggleTheme());
  el.querySelector('#btn-edit-profile-nav')?.addEventListener('click', () => actions.openEditProfileModal());
  el.querySelector('#btn-open-login')?.addEventListener('click', () => actions.openAuthModal('login'));
  el.querySelector('#btn-open-register')?.addEventListener('click', () => actions.openAuthModal('register'));
  el.querySelector('#btn-logout')?.addEventListener('click', () => actions.logout());
  el.querySelector('#btn-topup')?.addEventListener('click', () => actions.openTopUpModal());
}
