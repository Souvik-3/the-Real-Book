import { api, mediaUrlWithToken, uploadPostMultipart } from '../api.js';
import { state, SUBJECTS, esc, avatarHtml, fmtBytes, fmtMoney, fmtDate, toast } from '../state.js';

const viewedThisSession = new Set();

const POST_TYPE_LABELS = {
  discussion: '💬 Study Post',
  question: '❓ Question',
  lecture_video: '🎓 Lecture Video',
  solving_video: '💡 Solving Video',
  study_material: '📄 Study Material'
};

export function renderFeed(container, actions, filterMode = 'feed') {
  const u = state.user;
  const isTeacher = u?.role === 'teacher';
  const subjectChoices = SUBJECTS.filter(s => s !== 'All');

  const composerHtml = `
    <div class="card">
      <div class="composer-top">
        ${u ? avatarHtml(u) : `<span class="avatar" style="background:#65676b">?</span>`}
        <button class="composer-trigger" id="btn-toggle-composer">
          ${u ? `What are you studying or teaching today, ${esc(u.name.split(' ')[0])}?` : 'Sign in to post notes, questions, PDFs, or solving videos...'}
        </button>
      </div>
      <div class="composer-actions">
        <button class="composer-chip" data-open-type="discussion">💬 Study Post</button>
        <button class="composer-chip" data-open-type="question">❓ Ask Question</button>
        <button class="composer-chip" data-open-type="solving_video">💡 Solving Video</button>
        <button class="composer-chip" data-open-type="study_material">📄 Share PDF</button>
        ${isTeacher ? `<button class="composer-chip" style="color:var(--teacher);background:var(--teacher-soft);" data-open-type="lecture_video">🎓 Upload Paid/Free Lecture</button>` : ''}
      </div>

      ${state.composerOpen && u ? `
        <form id="post-composer-form" class="form-grid">
          ${state.composerDefaults.parentPostId ? `
            <div class="solving-banner" style="display:flex;justify-content:space-between;align-items:center;">
              <span>Uploading Solving Video for: "${esc(state.composerDefaults.parentTitle)}"</span>
              <button type="button" class="btn btn-secondary btn-sm" id="clear-parent-post">Cancel Reply</button>
            </div>
          ` : ''}
          <div class="form-row">
            <div class="field">
              <label>Post Category</label>
              <select name="postType" id="comp-post-type">
                <option value="discussion" ${state.composerDefaults.postType === 'discussion' ? 'selected' : ''}>Study Discussion</option>
                <option value="question" ${state.composerDefaults.postType === 'question' ? 'selected' : ''}>Ask a Question</option>
                <option value="solving_video" ${state.composerDefaults.postType === 'solving_video' ? 'selected' : ''}>Student Solving Video</option>
                <option value="study_material" ${state.composerDefaults.postType === 'study_material' ? 'selected' : ''}>Study Notes / PDF</option>
                ${isTeacher ? `<option value="lecture_video" ${state.composerDefaults.postType === 'lecture_video' ? 'selected' : ''}>Teacher Lecture Video (Monetizable)</option>` : ''}
              </select>
            </div>
            <div class="field">
              <label>Academic Subject</label>
              <select name="subject">
                ${subjectChoices.map(s => `<option value="${esc(s)}" ${state.subjectFilter === s ? 'selected' : ''}>${esc(s)}</option>`).join('')}
              </select>
            </div>
          </div>

          <div class="field">
            <label>Headline / Title</label>
            <input type="text" name="title" placeholder="e.g., Step-by-step solution to Integration by Parts" />
          </div>

          <div class="field">
            <label>Description / Explanation</label>
            <textarea name="content" rows="3" required placeholder="Write your academic notes, question, or video summary..."></textarea>
          </div>

          <div class="form-row">
            <div class="field">
              <label>Attach Video (.mp4, .webm, .mov)</label>
              <input type="file" name="video" accept="video/*" />
            </div>
            <div class="field">
              <label>Attach Study PDF (.pdf)</label>
              <input type="file" name="pdf" accept=".pdf,application/pdf" />
            </div>
          </div>

          ${isTeacher ? `
            <div class="form-row" id="teacher-monetize-row">
              <div class="field">
                <label>Video Title (Optional)</label>
                <input type="text" name="videoTitle" placeholder="Display name for your lecture video" />
              </div>
              <div class="field">
                <label>Video Price ($ USD — 0 for Free + $0.10/view)</label>
                <input type="number" name="videoPrice" min="0" max="500" step="0.5" value="0" />
              </div>
            </div>
          ` : ''}

          <div id="upload-progress-wrap" style="display:none;">
            <div style="font-size:12px;font-weight:700;margin-bottom:4px;" id="upload-progress-label">Uploading... 0%</div>
            <div class="progress-bar"><div class="progress-fill" id="upload-progress-fill" style="width:0%"></div></div>
          </div>

          <div style="display:flex;justify-content:flex-end;gap:8px;">
            <button type="button" class="btn btn-secondary" id="btn-cancel-composer">Cancel</button>
            <button type="submit" class="btn btn-primary">Publish to Feed</button>
          </div>
        </form>
      ` : ''}
    </div>
  `;

  const bannerHtml = filterMode === 'solving' ? `
    <div class="card" style="background:linear-gradient(135deg,#f5f3ff,#eff6ff);">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;">
        <div>
          <h2 style="margin:0 0 4px;font-size:18px;">💡 Student Solving Hub</h2>
          <p style="margin:0;font-size:13.5px;color:var(--text-muted);">
            Watch peer solving walkthroughs or upload your own solving video to help classmates!
          </p>
        </div>
        <button class="btn btn-primary" id="hub-upload-solving">+ Upload Solving Video</button>
      </div>
    </div>
  ` : '';

  const postsHtml = state.posts.length === 0
    ? `<div class="card empty-state">No educational posts match this filter yet. Be the first to post!</div>`
    : state.posts.map(p => renderPostCard(p)).join('');

  container.innerHTML = bannerHtml + composerHtml + postsHtml;

  // Bind Composer Events
  container.querySelector('#btn-toggle-composer')?.addEventListener('click', () => {
    if (!state.user) return actions.openAuthModal('login');
    state.composerOpen = !state.composerOpen;
    renderFeed(container, actions, filterMode);
  });

  container.querySelectorAll('[data-open-type]').forEach(btn => {
    btn.addEventListener('click', () => {
      if (!state.user) return actions.openAuthModal('login');
      state.composerOpen = true;
      state.composerDefaults = { postType: btn.dataset.openType, parentPostId: null, parentTitle: '' };
      renderFeed(container, actions, filterMode);
    });
  });

  container.querySelector('#hub-upload-solving')?.addEventListener('click', () => {
    if (!state.user) return actions.openAuthModal('login');
    state.composerOpen = true;
    state.composerDefaults = { postType: 'solving_video', parentPostId: null, parentTitle: '' };
    renderFeed(container, actions, filterMode);
  });

  container.querySelector('#btn-cancel-composer')?.addEventListener('click', () => {
    state.composerOpen = false;
    state.composerDefaults = { postType: 'discussion', parentPostId: null, parentTitle: '' };
    renderFeed(container, actions, filterMode);
  });

  container.querySelector('#clear-parent-post')?.addEventListener('click', () => {
    state.composerDefaults.parentPostId = null;
    state.composerDefaults.parentTitle = '';
    renderFeed(container, actions, filterMode);
  });

  container.querySelector('#post-composer-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const form = e.target;
    const fd = new FormData(form);
    if (state.composerDefaults.parentPostId) {
      fd.set('parentPostId', String(state.composerDefaults.parentPostId));
    }

    const hasFile = (form.video?.files?.length > 0) || (form.pdf?.files?.length > 0);
    const progWrap = container.querySelector('#upload-progress-wrap');
    const progLabel = container.querySelector('#upload-progress-label');
    const progFill = container.querySelector('#upload-progress-fill');

    try {
      if (hasFile) {
        progWrap.style.display = 'block';
        await uploadPostMultipart(fd, (pct) => {
          progLabel.textContent = `Uploading media... ${pct}%`;
          progFill.style.width = `${pct}%`;
        });
      } else {
        await api.createJsonPost({
          postType: fd.get('postType'),
          subject: fd.get('subject'),
          title: fd.get('title'),
          content: fd.get('content'),
          parentPostId: state.composerDefaults.parentPostId || null
        });
      }
      state.composerOpen = false;
      state.composerDefaults = { postType: 'discussion', parentPostId: null, parentTitle: '' };
      toast('Published to The Real Book!', 'success');
      await actions.refreshAll();
    } catch (err) {
      toast(err.message, 'error');
    }
  });

  bindPostCardEvents(container, actions);
}

export function renderPostCard(p) {
  const author = p.author || { name: 'User', role: 'student', avatarColor: '#1877f2' };
  const videos = (p.media || []).filter(m => m.kind === 'video');
  const pdfs = (p.media || []).filter(m => m.kind === 'pdf');
  const comments = p.comments || [];

  return `
    <article class="card" data-post-id="${p.id}">
      <div class="post-header">
        <div class="post-author">
          ${avatarHtml(author)}
          <div>
            <div class="post-author-name">
              <span>${esc(author.name)}</span>
              <span class="badge ${author.role === 'teacher' ? 'badge-teacher' : 'badge-student'}">${esc(author.role)}</span>
              <span class="badge badge-subject">${esc(p.subject)}</span>
            </div>
            <div class="post-meta">
              ${POST_TYPE_LABELS[p.postType] || esc(p.postType)} · ${fmtDate(p.createdAt)}
            </div>
          </div>
        </div>
        ${p.postType === 'question' ? `
          <button class="btn btn-outline btn-sm" data-solve-post="${p.id}" data-solve-title="${esc(p.title || p.content.slice(0, 40))}" data-solve-subj="${esc(p.subject)}">
            💡 Upload Solving Video
          </button>
        ` : ''}
      </div>

      ${p.parentTitle ? `
        <div class="solving-banner">💡 Solution Video for Question: "${esc(p.parentTitle)}"</div>
      ` : ''}

      ${p.title ? `<h3 class="post-title">${esc(p.title)}</h3>` : ''}
      <p class="post-body">${esc(p.content)}</p>

      ${videos.map(v => renderVideoAttachment(v)).join('')}
      ${pdfs.map(pdf => renderPdfAttachment(pdf)).join('')}

      <div class="post-stats">
        <span>👍 ${p.likesCount || 0} Helpful</span>
        <span>
          💬 ${comments.length} Comments
          ${p.solvingCount > 0 ? ` · 💡 ${p.solvingCount} Solving Videos` : ''}
        </span>
      </div>

      <div class="post-actions">
        <button class="action-btn ${p.likedByMe ? 'liked' : ''}" data-like-post="${p.id}">
          👍 ${p.likedByMe ? 'Helpful ✓' : 'Helpful'}
        </button>
        <button class="action-btn" data-focus-comment="${p.id}">
          💬 Comment
        </button>
        ${videos.length > 0 && videos[0].hasAccess ? `
          <a class="action-btn" href="${mediaUrlWithToken(videos[0].downloadUrl)}" download>
            ⬇️ Download Video
          </a>
        ` : ''}
      </div>

      <div class="comments-section">
        ${comments.map(c => `
          <div class="comment-item">
            ${avatarHtml(c, 'sm')}
            <div class="comment-bubble">
              <div style="font-weight:700;font-size:12.5px;">
                ${esc(c.authorName)}
                <span class="badge ${c.authorRole === 'teacher' ? 'badge-teacher' : 'badge-student'}" style="font-size:9px;padding:1px 6px;">${esc(c.authorRole)}</span>
              </div>
              <div>${esc(c.content)}</div>
            </div>
          </div>
        `).join('')}
        <form class="comment-form" data-comment-form="${p.id}">
          <input type="text" name="content" placeholder="${state.user ? 'Write an educational comment...' : 'Sign in to comment...'}" required />
          <button type="submit" class="btn btn-primary btn-sm">Send</button>
        </form>
      </div>
    </article>
  `;
}

export function renderVideoAttachment(v) {
  if (v.hasAccess) {
    return `
      <div class="media-box">
        <video controls preload="metadata" data-track-view="${v.id}" src="${mediaUrlWithToken(v.streamUrl)}"></video>
        <div class="media-footer">
          <div>
            <div style="font-weight:700;font-size:13.5px;">🎬 ${esc(v.title)}</div>
            <div style="font-size:12px;color:var(--text-muted);">
              ${v.viewsCount} views · ${v.downloadsCount} downloads · ${fmtBytes(v.sizeBytes)}
              ${v.price > 0 ? `<span class="badge badge-paid" style="margin-left:6px;">Unlocked (${fmtMoney(v.price)})</span>` : `<span class="badge badge-free" style="margin-left:6px;">Free</span>`}
            </div>
          </div>
          <a class="btn btn-outline btn-sm" href="${mediaUrlWithToken(v.downloadUrl)}" download>⬇️ Download Video</a>
        </div>
      </div>
    `;
  }

  return `
    <div class="media-box">
      <div class="locked-video">
        <div style="font-size:28px;margin-bottom:6px;">🔒</div>
        <div style="font-weight:800;font-size:16px;">${esc(v.title)}</div>
        <p style="font-size:13px;color:#cbd5e1;margin:6px 0 14px;">
          Premium Teacher Lecture · Unlock to stream HD video & download offline (${fmtBytes(v.sizeBytes)})
        </p>
        <button class="btn btn-teacher" data-unlock-video="${v.id}" data-video-price="${v.price}">
          Unlock Lecture for ${fmtMoney(v.price)}
        </button>
      </div>
    </div>
  `;
}

function renderPdfAttachment(pdf) {
  return `
    <div class="pdf-card">
      <div style="display:flex;align-items:center;gap:10px;min-width:0;">
        <span style="font-size:26px;">📕</span>
        <div style="min-width:0;">
          <div style="font-weight:700;font-size:13.5px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(pdf.title)}</div>
          <div style="font-size:12px;color:var(--text-muted);">PDF Study Resource · ${fmtBytes(pdf.sizeBytes)} · ${pdf.downloadsCount} downloads</div>
        </div>
      </div>
      <a class="btn btn-primary btn-sm" href="${mediaUrlWithToken(pdf.downloadUrl)}" download>⬇️ Download PDF</a>
    </div>
  `;
}

export function bindPostCardEvents(container, actions) {
  container.querySelectorAll('[data-like-post]').forEach(btn => {
    btn.addEventListener('click', async () => {
      if (!state.user) return actions.openAuthModal('login');
      try {
        await api.toggleLike(Number(btn.dataset.likePost));
        await actions.refreshFeedOnly();
      } catch (err) {
        toast(err.message, 'error');
      }
    });
  });

  container.querySelectorAll('[data-focus-comment]').forEach(btn => {
    btn.addEventListener('click', () => {
      const form = container.querySelector(`[data-comment-form="${btn.dataset.focusComment}"] input`);
      form?.focus();
    });
  });

  container.querySelectorAll('[data-comment-form]').forEach(form => {
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (!state.user) return actions.openAuthModal('login');
      const input = form.querySelector('input[name="content"]');
      const text = input.value.trim();
      if (!text) return;
      try {
        await api.addComment(Number(form.dataset.commentForm), text);
        input.value = '';
        await actions.refreshFeedOnly();
      } catch (err) {
        toast(err.message, 'error');
      }
    });
  });

  container.querySelectorAll('[data-solve-post]').forEach(btn => {
    btn.addEventListener('click', () => {
      if (!state.user) return actions.openAuthModal('login');
      state.composerOpen = true;
      state.composerDefaults = {
        postType: 'solving_video',
        parentPostId: Number(btn.dataset.solvePost),
        parentTitle: btn.dataset.solveTitle
      };
      state.subjectFilter = btn.dataset.solveSubj || state.subjectFilter;
      window.scrollTo({ top: 0, behavior: 'smooth' });
      actions.renderCurrentView();
    });
  });

  container.querySelectorAll('[data-unlock-video]').forEach(btn => {
    btn.addEventListener('click', async () => {
      if (!state.user) return actions.openAuthModal('login');
      const mediaId = Number(btn.dataset.unlockVideo);
      try {
        const res = await api.unlockVideo(mediaId);
        state.user.walletBalance = res.walletBalance;
        toast(`Unlocked! Teacher earned ${fmtMoney(res.teacherEarned || 0)}. Enjoy watching & downloading!`, 'success');
        await actions.refreshAll();
      } catch (err) {
        toast(err.message, 'error');
      }
    });
  });

  container.querySelectorAll('video[data-track-view]').forEach(vid => {
    vid.addEventListener('play', async () => {
      const id = Number(vid.dataset.trackView);
      if (viewedThisSession.has(id)) return;
      viewedThisSession.add(id);
      try {
        const res = await api.recordView(id);
        if (res.revenueGenerated > 0) {
          await actions.refreshUserSilently();
        }
      } catch {
        // Ignore view tracking error
      }
    });
  });
}
