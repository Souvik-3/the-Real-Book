import { api, uploadPostMultipart } from '../api.js';
import { state, SUBJECTS, esc, fmtMoney, fmtDate, toast } from '../state.js';

export function renderTeacherStudio(container, actions) {
  const u = state.user;
  if (!u || u.role !== 'teacher') {
    container.innerHTML = `
      <div class="card">
        <h2 style="margin:0 0 8px;">💰 Teacher Studio — Teach & Earn Money</h2>
        <p style="color:var(--text-muted);margin-top:0;">
          Create a <strong>Teacher account</strong> to upload educational video lectures, publish exams & PDFs, and earn money from every student view (<strong>$0.10/view</strong>) plus <strong>85%</strong> of paid course unlocks.
        </p>
        <div style="display:flex;gap:10px;flex-wrap:wrap;">
          <button class="btn btn-teacher" id="studio-create-teacher">Create Teacher Account</button>
          <button class="btn btn-outline" id="studio-demo-teacher">Try Teacher Demo (Prof. Elena)</button>
        </div>
      </div>
    `;
    container.querySelector('#studio-create-teacher')?.addEventListener('click', () => actions.openAuthModal('register'));
    container.querySelector('#studio-demo-teacher')?.addEventListener('click', () => actions.quickDemoLogin('elena@therealbook.edu', 'teacher123'));
    return;
  }

  const dash = state.teacherDashboard;
  if (!dash) {
    container.innerHTML = `<div class="card">Loading Teacher Studio...</div>`;
    return;
  }

  const subjectChoices = SUBJECTS.filter(s => s !== 'All');

  container.innerHTML = `
    <div class="card" style="background:linear-gradient(135deg,#f0fdfa,#eff6ff);">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;">
        <div>
          <h2 style="margin:0 0 4px;font-size:19px;">💰 Teacher Earnings Studio</h2>
          <div style="font-size:13px;color:var(--text-muted);">
            Earn <strong>${fmtMoney(dash.perViewRate)}/view</strong> on all lectures + <strong>${dash.saleSharePercent}%</strong> creator share on paid video unlocks.
          </div>
        </div>
        <span class="badge badge-teacher" style="font-size:12px;padding:6px 12px;">Verified Educator: ${esc(u.name)}</span>
      </div>
    </div>

    <div class="stat-grid">
      <div class="stat-card">
        <div class="stat-label">Available Balance</div>
        <div class="stat-val" style="color:var(--teacher);">${fmtMoney(dash.earningsBalance)}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Total Earned</div>
        <div class="stat-val">${fmtMoney(dash.totalEarned)}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Withdrawn</div>
        <div class="stat-val">${fmtMoney(dash.totalWithdrawn)}</div>
      </div>
      <div class="stat-card">
        <div class="stat-label">Views / Sales</div>
        <div class="stat-val">${dash.totalViews} / ${dash.totalSales}</div>
      </div>
    </div>

    <div class="grid-2">
      <div class="card">
        <div class="card-title">🎬 Upload Lecture Video & Earn</div>
        <form id="studio-upload-form" class="form-grid" style="margin-top:0;">
          <div class="field">
            <label>Lecture Title</label>
            <input type="text" name="title" required placeholder="e.g., Quantum Mechanics Wave Equation" />
          </div>
          <div class="form-row">
            <div class="field">
              <label>Subject</label>
              <select name="subject">
                ${subjectChoices.map(s => `<option value="${esc(s)}">${esc(s)}</option>`).join('')}
              </select>
            </div>
            <div class="field">
              <label>Price ($ USD — 0 for Free + View Revenue)</label>
              <input type="number" name="videoPrice" min="0" max="500" step="0.5" value="9.99" />
            </div>
          </div>
          <div class="field">
            <label>Lesson Description</label>
            <textarea name="content" rows="2" required placeholder="Describe what students will learn..."></textarea>
          </div>
          <div class="form-row">
            <div class="field">
              <label>Video File (.mp4, .webm, .mov)</label>
              <input type="file" name="video" accept="video/*" required />
            </div>
            <div class="field">
              <label>Optional PDF Handout (.pdf)</label>
              <input type="file" name="pdf" accept=".pdf,application/pdf" />
            </div>
          </div>
          <div id="studio-prog-wrap" style="display:none;">
            <div style="font-size:12px;font-weight:700;margin-bottom:4px;" id="studio-prog-label">Uploading... 0%</div>
            <div class="progress-bar"><div class="progress-fill" id="studio-prog-fill" style="width:0%"></div></div>
          </div>
          <button type="submit" class="btn btn-teacher">Publish Lecture Video</button>
        </form>
      </div>

      <div class="card">
        <div class="card-title">🏦 Withdraw Earnings</div>
        <p style="font-size:13px;color:var(--text-muted);margin-top:0;">
          Transfer your available creator balance (<strong>${fmtMoney(dash.earningsBalance)}</strong>) to your payout account.
        </p>
        <form id="studio-withdraw-form" class="form-grid" style="margin-top:0;">
          <div class="field">
            <label>Amount to Withdraw ($ USD)</label>
            <input type="number" name="amount" min="1" step="0.01" max="${dash.earningsBalance}" value="${Math.min(25, dash.earningsBalance).toFixed(2)}" required />
          </div>
          <div class="field">
            <label>Payout Method</label>
            <select name="method">
              <option value="Bank Transfer">Bank Transfer (ACH / Wire)</option>
              <option value="PayPal">PayPal Educator Payout</option>
              <option value="Mobile Banking">Mobile Banking</option>
            </select>
          </div>
          <button type="submit" class="btn btn-primary" ${dash.earningsBalance <= 0 ? 'disabled' : ''}>Request Payout</button>
        </form>
      </div>
    </div>

    <div class="card">
      <div class="card-title">📈 Uploaded Videos & Earnings Breakdown (${dash.videos.length})</div>
      ${dash.videos.length === 0 ? `<div class="empty-state">You haven't uploaded any videos yet.</div>` : `
        <div class="table-wrap">
          <table>
            <thead>
              <tr><th>Video Title</th><th>Subject</th><th>Pricing</th><th>Views</th><th>Downloads</th><th>Unlocks</th><th>Earned</th></tr>
            </thead>
            <tbody>
              ${dash.videos.map(v => `
                <tr>
                  <td><strong>${esc(v.title)}</strong></td>
                  <td><span class="badge badge-subject">${esc(v.subject)}</span></td>
                  <td>${v.price > 0 ? fmtMoney(v.price) : 'Free ($0.10/view)'}</td>
                  <td>${v.viewsCount}</td>
                  <td>${v.downloadsCount}</td>
                  <td>${v.salesCount}</td>
                  <td style="font-weight:800;color:var(--teacher);">${fmtMoney(v.earningsTotal)}</td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      `}
    </div>

    <div class="card">
      <div class="card-title">🧾 Recent Earnings & Payout Ledger</div>
      ${dash.transactions.length === 0 ? `<div class="empty-state">No transactions yet.</div>` : `
        <div class="table-wrap">
          <table>
            <thead>
              <tr><th>Type</th><th>Description</th><th>Amount</th><th>Date</th></tr>
            </thead>
            <tbody>
              ${dash.transactions.map(tx => `
                <tr>
                  <td><span class="badge ${tx.amount >= 0 ? 'badge-free' : 'badge-paid'}">${esc(tx.txType)}</span></td>
                  <td>${esc(tx.description)}</td>
                  <td style="font-weight:700;color:${tx.amount >= 0 ? 'var(--success)' : 'var(--danger)'};">
                    ${tx.amount >= 0 ? '+' : ''}${fmtMoney(tx.amount)}
                  </td>
                  <td>${fmtDate(tx.createdAt)}</td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      `}
    </div>
  `;

  container.querySelector('#studio-upload-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const form = e.target;
    const fd = new FormData(form);
    fd.set('postType', 'lecture_video');
    fd.set('videoTitle', fd.get('title'));

    const wrap = container.querySelector('#studio-prog-wrap');
    const lbl = container.querySelector('#studio-prog-label');
    const fill = container.querySelector('#studio-prog-fill');
    wrap.style.display = 'block';

    try {
      await uploadPostMultipart(fd, (pct) => {
        lbl.textContent = `Uploading video... ${pct}%`;
        fill.style.width = `${pct}%`;
      });
      toast('Lecture video published! Students can now watch and unlock it.', 'success');
      await actions.refreshAll();
    } catch (err) {
      toast(err.message, 'error');
    }
  });

  container.querySelector('#studio-withdraw-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    try {
      const res = await api.withdrawEarnings(Number(fd.get('amount')), fd.get('method'));
      toast(`Withdrew ${fmtMoney(res.withdrawn)} successfully!`, 'success');
      await actions.refreshAll();
    } catch (err) {
      toast(err.message, 'error');
    }
  });
}
