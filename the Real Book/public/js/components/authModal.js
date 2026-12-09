import { api, setToken } from '../api.js';
import { state, toast, fmtMoney, esc, initials, avatarHtml } from '../state.js';

export function showAuthModal(initialMode = 'login', onAuthSuccess) {
  const root = document.getElementById('modal-root');
  let mode = initialMode;

  function render() {
    root.innerHTML = `
      <div class="modal-backdrop" id="auth-backdrop">
        <div class="modal-card">
          <div class="modal-header">
            <div>
              <h2 style="margin:0;font-size:19px;">${mode === 'login' ? 'Sign In to The Real Book' : 'Create Your Educational Account'}</h2>
              <div style="font-size:12.5px;color:var(--text-muted);">Join as a Student or Teacher</div>
            </div>
            <button class="close-btn" id="auth-close">×</button>
          </div>

          <div style="display:flex;gap:8px;margin-bottom:14px;">
            <button class="btn ${mode === 'login' ? 'btn-primary' : 'btn-secondary'}" style="flex:1;" id="tab-login">Sign In</button>
            <button class="btn ${mode === 'register' ? 'btn-primary' : 'btn-secondary'}" style="flex:1;" id="tab-register">Create Account</button>
          </div>

          ${mode === 'login' ? `
            <form id="login-form" class="form-grid" style="margin-top:0;">
              <div class="field">
                <label>Email</label>
                <input type="email" name="email" required placeholder="amina@student.edu" />
              </div>
              <div class="field">
                <label>Password</label>
                <input type="password" name="password" required placeholder="••••••••" />
              </div>
              <button type="submit" class="btn btn-primary">Sign In</button>
            </form>
            <div style="margin-top:14px;padding-top:12px;border-top:1px solid var(--border);">
              <div style="font-size:12px;font-weight:700;color:var(--text-muted);margin-bottom:8px;">One-Click Demo Accounts:</div>
              <div style="display:flex;gap:8px;flex-wrap:wrap;">
                <button type="button" class="btn btn-outline btn-sm" id="btn-demo-stu">Student (Amina)</button>
                <button type="button" class="btn btn-teacher btn-sm" id="btn-demo-tea">Teacher (Prof. Elena)</button>
                <button type="button" class="btn btn-secondary btn-sm" id="btn-demo-tea2">Teacher (Dr. Marcus)</button>
              </div>
            </div>
          ` : `
            <form id="register-form" class="form-grid" style="margin-top:0;">
              <div class="avatar-upload-box">
                <span class="avatar lg" id="reg-avatar-preview" style="background:#1877f2;">?</span>
                <div class="field" style="flex:1;margin:0;">
                  <label>Profile Picture (optional, PNG/JPG/WebP)</label>
                  <input type="file" name="avatar" id="reg-avatar-input" accept="image/*" />
                </div>
              </div>
              <div class="form-row">
                <div class="field">
                  <label>Full Name</label>
                  <input type="text" name="name" id="reg-name-input" required placeholder="e.g., Prof. Alex Rivera" />
                </div>
                <div class="field">
                  <label>Account Type</label>
                  <select name="role" required>
                    <option value="student">Student (Learn, Solve, Exams)</option>
                    <option value="teacher">Teacher (Teach, Upload & Earn Money)</option>
                  </select>
                </div>
              </div>
              <div class="form-row">
                <div class="field">
                  <label>Email Address</label>
                  <input type="email" name="email" required placeholder="alex@edu.org" />
                </div>
                <div class="field">
                  <label>Password (min 4 chars)</label>
                  <input type="password" name="password" required minlength="4" placeholder="Create password" />
                </div>
              </div>
              <div class="field">
                <label>Academic Subjects</label>
                <input type="text" name="subjects" placeholder="Mathematics, Physics, Computer Science" />
              </div>
              <div class="field">
                <label>Short Academic Bio</label>
                <textarea name="bio" rows="2" placeholder="Tell students or teachers what you study or teach..."></textarea>
              </div>
              <button type="submit" class="btn btn-primary">Create Account</button>
            </form>
          `}
        </div>
      </div>
    `;

    root.querySelector('#auth-close').addEventListener('click', close);
    root.querySelector('#auth-backdrop').addEventListener('click', (e) => {
      if (e.target.id === 'auth-backdrop') close();
    });
    root.querySelector('#tab-login').addEventListener('click', () => { mode = 'login'; render(); });
    root.querySelector('#tab-register').addEventListener('click', () => { mode = 'register'; render(); });

    const regNameInput = root.querySelector('#reg-name-input');
    const regAvatarInput = root.querySelector('#reg-avatar-input');
    const regPreviewWrap = root.querySelector('#reg-avatar-preview');
    if (regNameInput && regPreviewWrap) {
      regNameInput.addEventListener('input', () => {
        if (regPreviewWrap.tagName !== 'IMG') {
          regPreviewWrap.textContent = regNameInput.value.trim() ? initials(regNameInput.value) : '?';
        }
      });
    }
    if (regAvatarInput) {
      regAvatarInput.addEventListener('change', () => {
        const file = regAvatarInput.files?.[0];
        if (!file) return;
        const url = URL.createObjectURL(file);
        const img = document.createElement('img');
        img.id = 'reg-avatar-preview';
        img.className = 'avatar lg avatar-img';
        img.src = url;
        img.alt = 'Profile preview';
        root.querySelector('#reg-avatar-preview')?.replaceWith(img);
      });
    }

    root.querySelector('#login-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      try {
        const res = await api.login(fd.get('email'), fd.get('password'));
        setToken(res.token);
        state.user = res.user;
        close();
        toast(`Welcome back, ${res.user.name}!`, 'success');
        onAuthSuccess();
      } catch (err) {
        toast(err.message, 'error');
      }
    });

    root.querySelector('#register-form')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      try {
        const res = await api.register(fd);
        setToken(res.token);
        state.user = res.user;
        close();
        toast(`Account created! Welcome, ${res.user.name}.`, 'success');
        onAuthSuccess();
      } catch (err) {
        toast(err.message, 'error');
      }
    });

    const quick = async (email, pw) => {
      try {
        const res = await api.login(email, pw);
        setToken(res.token);
        state.user = res.user;
        close();
        toast(`Signed in as ${res.user.name}`, 'success');
        onAuthSuccess();
      } catch (err) {
        toast(err.message, 'error');
      }
    };
    root.querySelector('#btn-demo-stu')?.addEventListener('click', () => quick('amina@student.edu', 'student123'));
    root.querySelector('#btn-demo-tea')?.addEventListener('click', () => quick('elena@therealbook.edu', 'teacher123'));
    root.querySelector('#btn-demo-tea2')?.addEventListener('click', () => quick('marcus@therealbook.edu', 'teacher123'));
  }

  function close() {
    root.innerHTML = '';
  }

  render();
}

export function showTopUpModal(onUpdated) {
  const root = document.getElementById('modal-root');
  root.innerHTML = `
    <div class="modal-backdrop" id="topup-backdrop">
      <div class="modal-card">
        <div class="modal-header">
          <h3 style="margin:0;">💳 EduCredits Wallet</h3>
          <button class="close-btn" id="topup-close">×</button>
        </div>
        <p style="font-size:13.5px;color:var(--text-muted);margin-top:0;">
          Current Balance: <strong>${fmtMoney(state.user?.walletBalance)}</strong>. Use credits to unlock paid Teacher masterclasses & downloadable lectures.
        </p>
        <form id="topup-form" class="form-grid">
          <div class="field">
            <label>Add Credits ($ USD)</label>
            <input type="number" name="amount" min="1" max="5000" step="1" value="25" required />
          </div>
          <div style="display:flex;gap:8px;flex-wrap:wrap;">
            <button type="button" class="btn btn-secondary btn-sm" data-amt="10">+$10</button>
            <button type="button" class="btn btn-secondary btn-sm" data-amt="25">+$25</button>
            <button type="button" class="btn btn-secondary btn-sm" data-amt="50">+$50</button>
            <button type="button" class="btn btn-secondary btn-sm" data-amt="100">+$100</button>
          </div>
          <button type="submit" class="btn btn-primary">Add EduCredits</button>
        </form>
      </div>
    </div>
  `;

  const close = () => { root.innerHTML = ''; };
  root.querySelector('#topup-close').addEventListener('click', close);
  root.querySelector('#topup-backdrop').addEventListener('click', (e) => {
    if (e.target.id === 'topup-backdrop') close();
  });
  root.querySelectorAll('[data-amt]').forEach(btn => {
    btn.addEventListener('click', () => {
      root.querySelector('input[name="amount"]').value = btn.dataset.amt;
    });
  });
  root.querySelector('#topup-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const amt = Number(new FormData(e.target).get('amount'));
    try {
      const res = await api.topUpWallet(amt);
      state.user = res.user;
      close();
      toast(`Added ${fmtMoney(amt)} to your EduCredits wallet!`, 'success');
      onUpdated();
    } catch (err) {
      toast(err.message, 'error');
    }
  });
}

export function showEditProfileModal(onSaved) {
  const u = state.user;
  if (!u) return;
  const root = document.getElementById('modal-root');
  const swatches = ['#1877f2', '#0f766e', '#7c3aed', '#db2777', '#ea580c', '#0284c7', '#16a34a', '#4f46e5'];
  let selectedColor = u.avatarColor || '#1877f2';
  let removeAvatar = false;

  root.innerHTML = `
    <div class="modal-backdrop" id="profile-backdrop">
      <div class="modal-card">
        <div class="modal-header">
          <div>
            <h3 style="margin:0;">✏️ Edit Profile Information</h3>
            <div style="font-size:12px;color:var(--text-muted);">Update your academic details (profile name is permanent)</div>
          </div>
          <button class="close-btn" id="profile-close">×</button>
        </div>

        <div style="display:flex;align-items:center;gap:12px;margin-bottom:14px;">
          ${avatarHtml(u, 'lg', 'profile-preview-avatar')}
          <div>
            <div style="font-weight:800;font-size:15px;">${esc(u.name)}</div>
            <span class="badge ${u.role === 'teacher' ? 'badge-teacher' : 'badge-student'}">${esc(u.role)}</span>
          </div>
        </div>

        <form id="edit-profile-form" class="form-grid" style="margin-top:0;">
          <div class="avatar-upload-box">
            <div class="field" style="flex:1;margin:0;">
              <label>Upload New Profile Picture (PNG/JPG/WebP)</label>
              <input type="file" name="avatar" id="edit-avatar-input" accept="image/*" />
            </div>
            ${u.avatarUrl ? `<button type="button" class="btn btn-secondary btn-sm" id="btn-remove-avatar">Remove Photo</button>` : ''}
          </div>
          <div class="field">
            <label>Full Name (cannot be changed)</label>
            <input type="text" value="${esc(u.name)}" disabled readonly />
          </div>
          <div class="field">
            <label>Email Address (read-only)</label>
            <input type="email" value="${esc(u.email)}" disabled readonly />
          </div>
          <div class="field">
            <label>Academic Subjects</label>
            <input type="text" name="subjects" value="${esc(u.subjects)}" required placeholder="Mathematics, Physics, Computer Science" />
          </div>
          <div class="field">
            <label>Academic Bio</label>
            <textarea name="bio" rows="3" placeholder="Tell students or teachers about your learning goals or expertise...">${esc(u.bio)}</textarea>
          </div>
          <div class="field">
            <label>Avatar Fallback Color</label>
            <div class="swatch-row" id="avatar-swatches">
              ${swatches.map(c => `
                <button type="button" class="swatch-btn ${c.toLowerCase() === selectedColor.toLowerCase() ? 'selected' : ''}" data-color="${c}" style="background:${c};" title="${c}"></button>
              `).join('')}
            </div>
          </div>
          <div style="display:flex;justify-content:flex-end;gap:8px;margin-top:4px;">
            <button type="button" class="btn btn-secondary" id="profile-cancel">Cancel</button>
            <button type="submit" class="btn btn-primary">Save Changes</button>
          </div>
        </form>
      </div>
    </div>
  `;

  const close = () => { root.innerHTML = ''; };
  root.querySelector('#profile-close').addEventListener('click', close);
  root.querySelector('#profile-cancel').addEventListener('click', close);
  root.querySelector('#profile-backdrop').addEventListener('click', (e) => {
    if (e.target.id === 'profile-backdrop') close();
  });

  const editAvatarInput = root.querySelector('#edit-avatar-input');
  editAvatarInput?.addEventListener('change', () => {
    const file = editAvatarInput.files?.[0];
    if (!file) return;
    removeAvatar = false;
    const url = URL.createObjectURL(file);
    const img = document.createElement('img');
    img.id = 'profile-preview-avatar';
    img.className = 'avatar lg avatar-img';
    img.src = url;
    img.alt = u.name;
    root.querySelector('#profile-preview-avatar')?.replaceWith(img);
  });

  root.querySelector('#btn-remove-avatar')?.addEventListener('click', () => {
    removeAvatar = true;
    if (editAvatarInput) editAvatarInput.value = '';
    const span = document.createElement('span');
    span.id = 'profile-preview-avatar';
    span.className = 'avatar lg';
    span.style.background = selectedColor;
    span.textContent = initials(u.name);
    root.querySelector('#profile-preview-avatar')?.replaceWith(span);
  });

  root.querySelectorAll('.swatch-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      selectedColor = btn.dataset.color;
      root.querySelectorAll('.swatch-btn').forEach(b => b.classList.remove('selected'));
      btn.classList.add('selected');
      const prev = root.querySelector('#profile-preview-avatar');
      if (prev && prev.tagName !== 'IMG') prev.style.background = selectedColor;
    });
  });

  root.querySelector('#edit-profile-form').addEventListener('submit', async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    fd.set('avatarColor', selectedColor);
    if (removeAvatar) fd.set('removeAvatar', 'true');
    try {
      const res = await api.updateProfile(fd);
      state.user = res.user;
      close();
      toast('Profile updated!', 'success');
      onSaved();
    } catch (err) {
      toast(err.message, 'error');
    }
  });
}
