import { mediaUrlWithToken, api } from '../api.js';
import { state, esc, fmtBytes, fmtMoney, toast } from '../state.js';

export function renderLibraryView(container, actions) {
  const pdfs = state.libraryItems.filter(i => i.kind === 'pdf');
  const videos = state.libraryItems.filter(i => i.kind === 'video');

  container.innerHTML = `
    <div class="card">
      <h2 style="margin:0 0 4px;font-size:18px;">📚 Study Library — Downloadable PDFs & Videos</h2>
      <p style="margin:0;font-size:13px;color:var(--text-muted);">
        Download lecture notes, cheat sheets, workbooks, and educational videos for offline revision.
      </p>
    </div>

    <div class="card">
      <div class="card-title">
        <span>📕 Study PDFs & Notes (${pdfs.length})</span>
      </div>
      ${pdfs.length === 0 ? `<div class="empty-state">No PDFs match your filter.</div>` : `
        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Title</th>
                <th>Subject</th>
                <th>Author</th>
                <th>Size</th>
                <th>Downloads</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              ${pdfs.map(p => `
                <tr>
                  <td><strong>${esc(p.title)}</strong></td>
                  <td><span class="badge badge-subject">${esc(p.subject)}</span></td>
                  <td>${esc(p.uploaderName)}</td>
                  <td>${fmtBytes(p.sizeBytes)}</td>
                  <td>${p.downloadsCount}</td>
                  <td>
                    <a class="btn btn-primary btn-sm" href="${mediaUrlWithToken(p.downloadUrl)}" download>⬇️ Download PDF</a>
                  </td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      `}
    </div>

    <div class="card">
      <div class="card-title">
        <span>🎬 Downloadable Lecture & Solving Videos (${videos.length})</span>
      </div>
      ${videos.length === 0 ? `<div class="empty-state">No videos match your filter.</div>` : `
        <div class="table-wrap">
          <table>
            <thead>
              <tr>
                <th>Video Title</th>
                <th>Subject</th>
                <th>Creator</th>
                <th>Views</th>
                <th>Downloads</th>
                <th>Access / Action</th>
              </tr>
            </thead>
            <tbody>
              ${videos.map(v => `
                <tr>
                  <td><strong>${esc(v.title)}</strong></td>
                  <td><span class="badge badge-subject">${esc(v.subject)}</span></td>
                  <td>${esc(v.uploaderName)}</td>
                  <td>${v.viewsCount}</td>
                  <td>${v.downloadsCount}</td>
                  <td>
                    ${v.hasAccess
                      ? `<a class="btn btn-outline btn-sm" href="${mediaUrlWithToken(v.downloadUrl)}" download>⬇️ Download Video</a>`
                      : `<button class="btn btn-teacher btn-sm" data-lib-unlock="${v.id}">🔒 Unlock (${fmtMoney(v.price)})</button>`
                    }
                  </td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      `}
    </div>
  `;

  container.querySelectorAll('[data-lib-unlock]').forEach(btn => {
    btn.addEventListener('click', async () => {
      if (!state.user) return actions.openAuthModal('login');
      try {
        const res = await api.unlockVideo(Number(btn.dataset.libUnlock));
        state.user.walletBalance = res.walletBalance;
        toast('Video unlocked! You can now stream and download it.', 'success');
        await actions.refreshAll();
      } catch (err) {
        toast(err.message, 'error');
      }
    });
  });
}
