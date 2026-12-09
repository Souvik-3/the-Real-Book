import { state, SUBJECTS, esc, avatarHtml, fmtMoney } from '../state.js';

export function renderSidebars(actions) {
  const left = document.getElementById('left-sidebar');
  const right = document.getElementById('right-sidebar');
  const u = state.user;

  left.innerHTML = `
    <div class="card">
      ${u ? `
        <div style="display:flex;align-items:center;gap:12px;">
          ${avatarHtml(u, 'lg')}
          <div style="min-width:0;">
            <div style="font-weight:800;font-size:15px;">${esc(u.name)}</div>
            <span class="badge ${u.role === 'teacher' ? 'badge-teacher' : 'badge-student'}">${esc(u.role)}</span>
          </div>
        </div>
        <p style="font-size:12.5px;color:var(--text-muted);margin:10px 0 8px;">${esc(u.bio || 'Passionate learner on The Real Book.')}</p>
        <div style="font-size:12px;color:var(--text-muted);">
          <strong>Subjects:</strong> ${esc(u.subjects)}
        </div>
        <div style="margin-top:12px;display:flex;gap:8px;flex-wrap:wrap;">
          <button class="btn btn-secondary btn-sm" id="side-edit-profile">✏️ Edit Profile</button>
          <button class="btn btn-outline btn-sm" id="side-topup">Wallet: ${fmtMoney(u.walletBalance)}</button>
          ${u.role === 'teacher' ? `
            <button class="btn btn-teacher btn-sm" data-nav="studio">Studio: ${fmtMoney(u.earningsBalance)}</button>
          ` : ''}
        </div>
      ` : `
        <div style="font-weight:800;font-size:15px;margin-bottom:6px;">Welcome to The Real Book</div>
        <p style="font-size:12.5px;color:var(--text-muted);margin:0 0 12px;">
          A strictly educational social network where students post, solve problems on video, give exams & download resources, and teachers earn money from lectures.
        </p>
        <div style="display:flex;flex-direction:column;gap:8px;">
          <button class="btn btn-primary btn-sm" id="demo-student">Quick Login: Student Demo</button>
          <button class="btn btn-teacher btn-sm" id="demo-teacher">Quick Login: Teacher Demo</button>
          <button class="btn btn-secondary btn-sm" id="side-register">Create Teacher / Student Account</button>
        </div>
      `}
    </div>

    <div class="card">
      <div class="card-title">Academic Subjects</div>
      <div style="display:flex;flex-direction:column;gap:2px;">
        ${SUBJECTS.map(subj => `
          <button class="sidebar-link ${state.subjectFilter === subj ? 'active' : ''}" data-subj="${esc(subj)}">
            <span>${subj === 'All' ? '🌐 All Subjects' : '📘 ' + esc(subj)}</span>
          </button>
        `).join('')}
      </div>
    </div>
  `;

  left.querySelectorAll('[data-subj]').forEach(btn => {
    btn.addEventListener('click', () => actions.setSubject(btn.dataset.subj));
  });
  left.querySelectorAll('[data-nav]').forEach(btn => {
    btn.addEventListener('click', () => actions.switchTab(btn.dataset.nav));
  });
  left.querySelector('#side-edit-profile')?.addEventListener('click', () => actions.openEditProfileModal());
  left.querySelector('#side-topup')?.addEventListener('click', () => actions.openTopUpModal());
  left.querySelector('#side-register')?.addEventListener('click', () => actions.openAuthModal('register'));
  left.querySelector('#demo-student')?.addEventListener('click', () => actions.quickDemoLogin('amina@student.edu', 'student123'));
  left.querySelector('#demo-teacher')?.addEventListener('click', () => actions.quickDemoLogin('elena@therealbook.edu', 'teacher123'));

  // Right Sidebar
  const topExams = state.exams.slice(0, 3);
  const topTeachers = state.teachers.slice(0, 4);

  right.innerHTML = `
    <div class="card">
      <div class="card-title">
        <span>📝 Active Exams</span>
        <button class="btn btn-secondary btn-sm" data-nav="exams">See all</button>
      </div>
      ${topExams.length === 0 ? `<div style="font-size:13px;color:var(--text-muted);">No exams yet.</div>` : topExams.map(ex => `
        <div class="mini-item">
          <div style="font-weight:700;font-size:13.5px;">${esc(ex.title)}</div>
          <div style="font-size:12px;color:var(--text-muted);margin:3px 0 8px;">
            <span class="badge badge-subject">${esc(ex.subject)}</span>
            · ${ex.questionCount} Qs · ${ex.durationMinutes} min
          </div>
          <button class="btn btn-primary btn-sm" data-take-exam="${ex.id}">Give Exam</button>
        </div>
      `).join('')}
    </div>

    <div class="card">
      <div class="card-title">
        <span>🏆 Top Earning Teachers</span>
        <button class="btn btn-secondary btn-sm" data-nav="studio">Studio</button>
      </div>
      ${topTeachers.map(t => `
        <div class="mini-item" style="display:flex;align-items:center;gap:10px;">
          ${avatarHtml(t)}
          <div style="flex:1;min-width:0;">
            <div style="font-weight:700;font-size:13px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(t.name)}</div>
            <div style="font-size:11.5px;color:var(--text-muted);">${t.videoCount} videos · ${t.totalViews} views</div>
          </div>
          <span class="badge badge-teacher">${fmtMoney(t.totalEarned)}</span>
        </div>
      `).join('')}
    </div>

    <div class="card" style="background:linear-gradient(135deg,#eff6ff,#f0fdfa);">
      <div style="font-weight:800;font-size:13.5px;margin-bottom:4px;">🎓 100% Education Policy</div>
      <p style="font-size:12px;color:var(--text-muted);margin:0;">
        Every post, video, PDF, and exam is strictly academic. Teachers earn <strong>$0.10/view</strong> plus <strong>85%</strong> on paid lecture unlocks.
      </p>
    </div>
  `;

  right.querySelectorAll('[data-nav]').forEach(btn => {
    btn.addEventListener('click', () => actions.switchTab(btn.dataset.nav));
  });
  right.querySelectorAll('[data-take-exam]').forEach(btn => {
    btn.addEventListener('click', () => actions.startExam(Number(btn.dataset.takeExam)));
  });
}
