import { state, esc, fmtBytes, fmtMoney } from '../state.js';
import { renderVideoAttachment, bindPostCardEvents } from './feed.js';

export function renderVideosView(container, actions) {
  const videos = state.libraryItems.filter(i => i.kind === 'video');

  container.innerHTML = `
    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;">
        <div>
          <h2 style="margin:0 0 4px;font-size:18px;">🎬 Educational Video Hub</h2>
          <p style="margin:0;font-size:13px;color:var(--text-muted);">
            Watch Teacher lectures & Student solving walkthroughs, or download videos for offline study.
          </p>
        </div>
        <div style="display:flex;gap:8px;">
          <button class="btn btn-primary btn-sm" id="vid-upload-solving">+ Upload Solving Video</button>
          ${state.user?.role === 'teacher' ? `<button class="btn btn-teacher btn-sm" id="vid-upload-lecture">+ Upload Teacher Lecture</button>` : ''}
        </div>
      </div>
    </div>

    ${videos.length === 0 ? `<div class="card empty-state">No videos found for this subject/search.</div>` : `
      <div class="grid-2">
        ${videos.map(v => `
          <div class="card">
            <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;margin-bottom:8px;">
              <span class="badge ${v.uploaderRole === 'teacher' ? 'badge-teacher' : 'badge-student'}">
                ${v.uploaderRole === 'teacher' ? '🎓 Teacher Lecture' : '💡 Student Solving'}
              </span>
              <span class="badge badge-subject">${esc(v.subject)}</span>
            </div>
            <div style="font-weight:800;font-size:15px;">${esc(v.title)}</div>
            <div style="font-size:12px;color:var(--text-muted);margin:3px 0 10px;">
              By <strong>${esc(v.uploaderName)}</strong> · ${v.viewsCount} views · ${fmtBytes(v.sizeBytes)}
              ${v.price > 0 ? ` · <strong>${fmtMoney(v.price)}</strong>` : ' · Free'}
            </div>
            ${renderVideoAttachment(v)}
          </div>
        `).join('')}
      </div>
    `}
  `;

  container.querySelector('#vid-upload-solving')?.addEventListener('click', () => {
    if (!state.user) return actions.openAuthModal('login');
    state.composerOpen = true;
    state.composerDefaults = { postType: 'solving_video', parentPostId: null, parentTitle: '' };
    actions.switchTab('feed');
  });

  container.querySelector('#vid-upload-lecture')?.addEventListener('click', () => {
    actions.switchTab('studio');
  });

  bindPostCardEvents(container, actions);
}
