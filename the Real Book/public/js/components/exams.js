import { api } from '../api.js';
import { state, SUBJECTS, esc, fmtDate, toast } from '../state.js';

let activeExamSession = null; // { exam, answers, remainingSec, timerId, result }
let showCreateExamForm = false;

export function renderExamsView(container, actions) {
  if (activeExamSession) {
    renderExamRunner(container, actions);
    return;
  }

  const isTeacher = state.user?.role === 'teacher';
  const subjectChoices = SUBJECTS.filter(s => s !== 'All');

  container.innerHTML = `
    <div class="card">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;">
        <div>
          <h2 style="margin:0 0 4px;font-size:18px;">📝 Exam & Assessment Center</h2>
          <p style="margin:0;font-size:13px;color:var(--text-muted);">
            Give timed academic exams, receive instant auto-grading, and review step-by-step explanations.
          </p>
        </div>
        ${isTeacher ? `
          <button class="btn btn-teacher" id="btn-toggle-exam-builder">
            ${showCreateExamForm ? 'Close Exam Builder' : '+ Create New Exam'}
          </button>
        ` : ''}
      </div>
    </div>

    ${showCreateExamForm && isTeacher ? renderExamBuilder(subjectChoices) : ''}

    <div class="grid-2">
      ${state.exams.length === 0 ? `<div class="card empty-state">No exams available for this subject yet.</div>` :
        state.exams.map(ex => `
          <div class="card" style="display:flex;flex-direction:column;justify-content:space-between;gap:12px;">
            <div>
              <div style="display:flex;justify-content:space-between;align-items:center;gap:6px;margin-bottom:6px;">
                <span class="badge badge-subject">${esc(ex.subject)}</span>
                <span style="font-size:12px;color:var(--text-muted);">⏱ ${ex.durationMinutes} min · Pass ${ex.passingPercent}%</span>
              </div>
              <h3 style="margin:0 0 6px;font-size:16px;">${esc(ex.title)}</h3>
              <p style="margin:0;font-size:13px;color:var(--text-muted);">${esc(ex.description)}</p>
              <div style="font-size:12px;color:var(--text-muted);margin-top:8px;">
                By <strong>${esc(ex.creatorName)}</strong> · ${ex.questionCount} questions · ${ex.attemptCount} attempts
              </div>
              ${ex.myLastAttempt ? `
                <div style="margin-top:8px;font-size:12.5px;font-weight:700;color:${ex.myLastAttempt.passed ? 'var(--success)' : 'var(--danger)'};">
                  Last Score: ${ex.myLastAttempt.score}/${ex.myLastAttempt.totalQuestions} (${ex.myLastAttempt.percent}%) — ${ex.myLastAttempt.passed ? 'PASSED' : 'NEEDS REVIEW'}
                </div>
              ` : ''}
            </div>
            <button class="btn btn-primary" data-start-exam="${ex.id}">Give Exam Now</button>
          </div>
        `).join('')
      }
    </div>

    ${state.user && state.myAttempts.length > 0 ? `
      <div class="card">
        <div class="card-title">📊 My Exam Attempt History</div>
        <div class="table-wrap">
          <table>
            <thead>
              <tr><th>Exam</th><th>Subject</th><th>Score</th><th>Result</th><th>Date</th></tr>
            </thead>
            <tbody>
              ${state.myAttempts.map(a => `
                <tr>
                  <td><strong>${esc(a.examTitle)}</strong></td>
                  <td><span class="badge badge-subject">${esc(a.subject)}</span></td>
                  <td>${a.score}/${a.totalQuestions} (${a.percent}%)</td>
                  <td><span class="badge ${a.passed ? 'badge-free' : 'badge-paid'}">${a.passed ? 'Passed' : 'Failed'}</span></td>
                  <td>${fmtDate(a.createdAt)}</td>
                </tr>
              `).join('')}
            </tbody>
          </table>
        </div>
      </div>
    ` : ''}
  `;

  container.querySelector('#btn-toggle-exam-builder')?.addEventListener('click', () => {
    showCreateExamForm = !showCreateExamForm;
    renderExamsView(container, actions);
  });

  container.querySelectorAll('[data-start-exam]').forEach(btn => {
    btn.addEventListener('click', () => launchExam(Number(btn.dataset.startExam), container, actions));
  });

  bindExamBuilderEvents(container, actions);
}

export async function launchExam(examId, container, actions) {
  if (!state.user) {
    actions.openAuthModal('login');
    return;
  }
  try {
    const res = await api.getExam(examId);
    const exam = res.exam;
    if (activeExamSession?.timerId) clearInterval(activeExamSession.timerId);
    activeExamSession = {
      exam,
      answers: new Array(exam.questions.length).fill(-1),
      remainingSec: (exam.durationMinutes || 10) * 60,
      timerId: null,
      result: null
    };
    activeExamSession.timerId = setInterval(() => {
      if (!activeExamSession || activeExamSession.result) {
        clearInterval(activeExamSession?.timerId);
        return;
      }
      activeExamSession.remainingSec--;
      const badge = document.getElementById('exam-timer-badge');
      if (badge) badge.textContent = formatTime(activeExamSession.remainingSec);
      if (activeExamSession.remainingSec <= 0) {
        clearInterval(activeExamSession.timerId);
        submitActiveExam(container, actions);
      }
    }, 1000);
    renderExamRunner(container, actions);
  } catch (err) {
    toast(err.message, 'error');
  }
}

function renderExamRunner(container, actions) {
  const { exam, answers, remainingSec, result } = activeExamSession;

  if (result) {
    container.innerHTML = `
      <div class="card">
        <div style="display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:12px;">
          <div>
            <span class="badge ${result.passed ? 'badge-free' : 'badge-paid'}">${result.passed ? 'PASSED ✓' : 'NOT PASSED'}</span>
            <h2 style="margin:6px 0 4px;">${esc(result.examTitle)}</h2>
            <div style="font-size:15px;font-weight:700;">
              Your Score: ${result.score} / ${result.totalQuestions} (${result.percent}%) · Passing: ${result.passingPercent}%
            </div>
          </div>
          <button class="btn btn-primary" id="btn-exit-exam">Back to All Exams</button>
        </div>
      </div>

      ${result.review.map((r, idx) => `
        <div class="card">
          <div style="font-weight:700;margin-bottom:8px;">
            Q${idx + 1}. ${esc(r.questionText)}
            <span class="badge ${r.isCorrect ? 'badge-free' : 'badge-paid'}" style="margin-left:6px;">
              ${r.isCorrect ? 'Correct' : 'Incorrect'}
            </span>
          </div>
          ${r.options.map((opt, oi) => {
            let style = '';
            if (oi === r.correctIndex) style = 'border-color:var(--success);background:#dcfce7;';
            else if (oi === r.chosenIndex && !r.isCorrect) style = 'border-color:var(--danger);background:#fee2e2;';
            return `<div class="exam-option" style="cursor:default;${style}">
              <strong>${String.fromCharCode(65 + oi)}.</strong> ${esc(opt)}
              ${oi === r.correctIndex ? ' ✓' : ''}
              ${oi === r.chosenIndex && oi !== r.correctIndex ? ' (Your answer)' : ''}
            </div>`;
          }).join('')}
          ${r.explanation ? `<div style="margin-top:8px;font-size:12.5px;color:var(--text-muted);"><strong>Explanation:</strong> ${esc(r.explanation)}</div>` : ''}
        </div>
      `).join('')}
    `;

    container.querySelector('#btn-exit-exam').addEventListener('click', async () => {
      activeExamSession = null;
      await actions.refreshAll();
    });
    return;
  }

  container.innerHTML = `
    <div class="card" style="position:sticky;top:68px;z-index:20;">
      <div style="display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;">
        <div>
          <h2 style="margin:0;font-size:17px;">${esc(exam.title)}</h2>
          <div style="font-size:12.5px;color:var(--text-muted);">${esc(exam.subject)} · ${exam.questions.length} Questions · Pass: ${exam.passingPercent}%</div>
        </div>
        <div style="display:flex;align-items:center;gap:10px;">
          <span class="timer-pill" id="exam-timer-badge">⏱ ${formatTime(remainingSec)}</span>
          <button class="btn btn-secondary btn-sm" id="btn-abort-exam">Exit</button>
        </div>
      </div>
    </div>

    <form id="exam-submit-form" style="display:flex;flex-direction:column;gap:14px;">
      ${exam.questions.map((q, qi) => `
        <div class="card">
          <div style="font-weight:700;font-size:15px;margin-bottom:8px;">Q${qi + 1}. ${esc(q.questionText)}</div>
          ${q.options.map((opt, oi) => `
            <label class="exam-option ${answers[qi] === oi ? 'selected' : ''}">
              <input type="radio" name="q_${qi}" value="${oi}" ${answers[qi] === oi ? 'checked' : ''} />
              <span><strong>${String.fromCharCode(65 + oi)}.</strong> ${esc(opt)}</span>
            </label>
          `).join('')}
        </div>
      `).join('')}
      <div class="card" style="display:flex;justify-content:flex-end;gap:10px;">
        <button type="submit" class="btn btn-primary">Submit Exam for Grading</button>
      </div>
    </form>
  `;

  container.querySelectorAll('input[type="radio"]').forEach(radio => {
    radio.addEventListener('change', (e) => {
      const qi = Number(e.target.name.split('_')[1]);
      activeExamSession.answers[qi] = Number(e.target.value);
      renderExamRunner(container, actions);
    });
  });

  container.querySelector('#btn-abort-exam').addEventListener('click', () => {
    if (activeExamSession?.timerId) clearInterval(activeExamSession.timerId);
    activeExamSession = null;
    renderExamsView(container, actions);
  });

  container.querySelector('#exam-submit-form').addEventListener('submit', (e) => {
    e.preventDefault();
    submitActiveExam(container, actions);
  });
}

async function submitActiveExam(container, actions) {
  if (!activeExamSession) return;
  if (activeExamSession.timerId) clearInterval(activeExamSession.timerId);
  try {
    const res = await api.submitExam(activeExamSession.exam.id, activeExamSession.answers);
    activeExamSession.result = res;
    toast(`Exam graded: ${res.score}/${res.totalQuestions} (${res.percent}%)`, res.passed ? 'success' : 'info');
    renderExamRunner(container, actions);
  } catch (err) {
    toast(err.message, 'error');
  }
}

function formatTime(sec) {
  const s = Math.max(0, sec);
  const m = Math.floor(s / 60);
  const r = s % 60;
  return `${String(m).padStart(2, '0')}:${String(r).padStart(2, '0')}`;
}

function renderExamBuilder(subjectChoices) {
  return `
    <div class="card">
      <div class="card-title">🧑‍🏫 Teacher Exam Builder</div>
      <form id="create-exam-form" class="form-grid" style="margin-top:0;">
        <div class="form-row">
          <div class="field">
            <label>Exam Title</label>
            <input type="text" name="title" required placeholder="e.g., Linear Algebra Midterm Quiz" />
          </div>
          <div class="field">
            <label>Subject</label>
            <select name="subject">
              ${subjectChoices.map(s => `<option value="${esc(s)}">${esc(s)}</option>`).join('')}
            </select>
          </div>
        </div>
        <div class="form-row">
          <div class="field">
            <label>Duration (minutes)</label>
            <input type="number" name="durationMinutes" min="1" max="180" value="10" required />
          </div>
          <div class="field">
            <label>Passing Score (%)</label>
            <input type="number" name="passingPercent" min="1" max="100" value="60" required />
          </div>
        </div>
        <div class="field">
          <label>Description</label>
          <input type="text" name="description" placeholder="Brief instructions for students..." />
        </div>
        <div id="builder-questions-list" style="display:flex;flex-direction:column;gap:12px;">
          ${builderQuestionBlock(0)}
        </div>
        <div style="display:flex;justify-content:space-between;align-items:center;">
          <button type="button" class="btn btn-secondary btn-sm" id="btn-add-question">+ Add Question</button>
          <button type="submit" class="btn btn-teacher">Publish Exam</button>
        </div>
      </form>
    </div>
  `;
}

function builderQuestionBlock(idx) {
  return `
    <div class="card" style="background:var(--surface-alt);box-shadow:none;" data-q-idx="${idx}">
      <div style="font-weight:700;font-size:13px;margin-bottom:8px;">Question #${idx + 1}</div>
      <div class="field">
        <input type="text" name="q_text_${idx}" required placeholder="Enter question prompt..." />
      </div>
      <div class="form-row" style="margin-top:8px;">
        <div class="field"><input type="text" name="q_${idx}_opt0" required placeholder="Option A" /></div>
        <div class="field"><input type="text" name="q_${idx}_opt1" required placeholder="Option B" /></div>
        <div class="field"><input type="text" name="q_${idx}_opt2" required placeholder="Option C" /></div>
        <div class="field"><input type="text" name="q_${idx}_opt3" required placeholder="Option D" /></div>
      </div>
      <div class="form-row" style="margin-top:8px;">
        <div class="field">
          <label>Correct Option</label>
          <select name="q_${idx}_correct">
            <option value="0">Option A</option>
            <option value="1">Option B</option>
            <option value="2">Option C</option>
            <option value="3">Option D</option>
          </select>
        </div>
        <div class="field">
          <label>Explanation (shown after grading)</label>
          <input type="text" name="q_${idx}_exp" placeholder="Why is this correct?" />
        </div>
      </div>
    </div>
  `;
}

function bindExamBuilderEvents(container, actions) {
  let qCount = 1;
  container.querySelector('#btn-add-question')?.addEventListener('click', () => {
    const list = container.querySelector('#builder-questions-list');
    const wrap = document.createElement('div');
    wrap.innerHTML = builderQuestionBlock(qCount++);
    list.appendChild(wrap.firstElementChild);
  });

  container.querySelector('#create-exam-form')?.addEventListener('submit', async (e) => {
    e.preventDefault();
    const fd = new FormData(e.target);
    const blocks = container.querySelectorAll('[data-q-idx]');
    const questions = [];
    blocks.forEach(b => {
      const idx = b.dataset.qIdx;
      questions.push({
        questionText: fd.get(`q_text_${idx}`),
        options: [
          fd.get(`q_${idx}_opt0`),
          fd.get(`q_${idx}_opt1`),
          fd.get(`q_${idx}_opt2`),
          fd.get(`q_${idx}_opt3`)
        ],
        correctIndex: Number(fd.get(`q_${idx}_correct`)),
        explanation: fd.get(`q_${idx}_exp`) || ''
      });
    });

    try {
      await api.createExam({
        title: fd.get('title'),
        subject: fd.get('subject'),
        description: fd.get('description'),
        durationMinutes: Number(fd.get('durationMinutes')),
        passingPercent: Number(fd.get('passingPercent')),
        questions
      });
      showCreateExamForm = false;
      toast('Exam published for students!', 'success');
      await actions.refreshAll();
    } catch (err) {
      toast(err.message, 'error');
    }
  });
}
