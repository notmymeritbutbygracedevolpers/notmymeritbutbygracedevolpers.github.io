/* VII Sem Prep v2 — daily levels, structured answers, PYQ bank, syllabus, sprint, archive.
   Vanilla JS, no build step, works offline (service worker) and from file://. */
(function () {
  'use strict';
  const C = window.CORE, A = window.ANSWERS || {}, AR = window.ARCHIVE || [];
  const SUBJ = ['OBG', 'CHN', 'NR'];
  const SHORT = { OBG: 'OBG', CHN: 'CHN II', NR: 'NR&S' };
  const CATS = [['ESSAY', 'Long Essay', '15/20 marks'], ['SN', 'Short Notes', '5 marks'], ['SA', 'Short Answer', '2 marks'], ['MCQ', 'MCQ', '1 mark']];
  const CATN = { ESSAY: 'Long Essay', SN: 'Short Notes', SA: 'Short Answer', MCQ: 'MCQ', UNK: 'Other' };

  /* data/updates.js – small add-on file for later edits (e.g. made with another AI). Applied on top of the main data. */
  (function applyUpdates(U) {
    if (!U) return;
    try {
      (U.topics || []).forEach(n => {
        const sj = C.subjects[n.subject]; if (!sj || !n.id || !n.name || sj.topics[n.id]) return;
        const un = sj.units.find(u => u.name === n.unit) || sj.units[sj.units.length - 1];
        sj.topics[n.id] = { id: n.id, unit: un.name, name: n.name, star: n.star || 1, n: 0, e: 0, sn: 0, sa: 0, mcq: 0, dr: 0, univ: [], y0: null, y1: null, score: 0, legacy: false, q: {}, pat: {}, asked: [] };
        un.topics.push(n.id);
      });
      Object.entries(U.answers || {}).forEach(([id, x]) => {
        if (!x || !Array.isArray(x.sections)) return;
        A[id] = Object.assign({ id, defs: [], recall: [], mcq: [], tip: '', write: '' }, x, { id });
        const t = C.subjects[id.split('-')[0]] && C.subjects[id.split('-')[0]].topics[id]; if (t) { t.asked = []; Object.values(t.q).forEach(qs => qs.forEach(q => { delete q.x; })); }
      });
      const KEYS = { ESSAY: 'e', SN: 'sn', SA: 'sa', MCQ: 'mcq' };
      // dropSources: remove every question that came only from a bad copy of a paper (e.g. an OCR-garbled scan)
      (U.dropSources || []).forEach(d => {
        const sj = C.subjects[d.s]; if (!sj || !d.tag) return;
        Object.values(sj.topics).forEach(t => Object.entries(t.q).forEach(([cat, qs]) => {
          t.q[cat] = qs.filter(q => {
            const i = (q.s || []).indexOf(d.tag); if (i < 0) return true;
            q.s.splice(i, 1); q.c = (q.c || 1) - 1; t.n = Math.max(0, t.n - 1); if (KEYS[cat]) t[KEYS[cat]] = Math.max(0, (t[KEYS[cat]] || 0) - 1);
            if (q.d && d.drmgr) t.dr = Math.max(0, (t.dr || 0) - 1);
            const p = t.pat && t.pat[cat]; if (p) { p.n = Math.max(0, p.n - 1); if (q.c <= 0) p.k = Math.max(0, p.k - 1); if (!p.n) delete t.pat[cat]; }
            return q.c > 0;
          });
        }));
      });
      const normQ = x => String(x).toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
      (U.questions || []).forEach(q => {
        const sj = C.subjects[(q.topic || '').split('-')[0]], t = sj && sj.topics[q.topic];
        if (!t || !q.t || !['ESSAY', 'SN', 'SA', 'MCQ'].includes(q.cat)) return;
        const c = q.c || 1, list = (t.q[q.cat] = t.q[q.cat] || []);
        const same = q.merge ? list.find(x => normQ(x.t) === normQ(q.t)) : null;
        if (same) { same.c = (same.c || 1) + c; (q.s || []).forEach(x => { if (!same.s.includes(x)) same.s.push(x); }); if (q.d) same.d = true; }
        else list.unshift({ t: q.t, c, s: q.s || [], m: 0, d: !!q.d });
        t.n += c; const k = { ESSAY: 'e', SN: 'sn', SA: 'sa', MCQ: 'mcq' }[q.cat]; t[k] = (t[k] || 0) + c; if (q.d) t.dr = (t.dr || 0) + c;
        const p = (t.pat = t.pat || {})[q.cat] = t.pat[q.cat] || { n: 0, k: 0, y: 0, ex: q.t, dr: 0 };
        const y = Math.max(0, ...(q.s || []).map(x => +((String(x).match(/(?:19|20)\d\d/) || [0])[0])));
        p.n += c; p.k++; p.y = Math.max(p.y || 0, y); if (q.d) p.dr++;
        if (y) t.y1 = Math.max(t.y1 || 0, y);
      });
      (U.archive || []).forEach(p => { if (p && p.s && p.secs && p.replace) { for (let i = AR.length - 1; i >= 0; i--) if (AR[i].s === p.s && AR[i].u === p.u && AR[i].y === p.y && AR[i].m === p.m) AR.splice(i, 1); } });
      (U.archive || []).forEach(p => { if (p && p.s && p.secs) AR.push(Object.assign({ u: '', tag: '', y: null, m: '', t: 'University', code: '', id: '', url: '' }, p)); });
      if (U.books && typeof U.books === 'object') { C.books = C.books || {}; Object.entries(U.books).forEach(([u, bs]) => { if (Array.isArray(bs)) C.books[u] = bs; }); }
      if (U.notebooks && typeof U.notebooks === 'object') { C.notebooks = Object.assign(C.notebooks || {}, U.notebooks); }
      if (typeof U.exam === 'string' && /^\d{4}-\d\d-\d\d$/.test(U.exam)) C.exam = U.exam;
      if (Array.isArray(U.exams)) C.exams = U.exams;
      (U.plan || []).forEach(d => { if (d && d.date && d.kind && !C.plan.some(x => x.date === d.date)) C.plan.push(Object.assign({ phase: 3, mock: null, note: '', blocks: [] }, d)); });
      C.plan.sort((a, b) => a.date < b.date ? -1 : 1);
    } catch (e) { console.warn('updates.js skipped', e); }
  })(window.UPDATES);
  /* data/model.js – revision (model) exam timetable + teacher's important questions; data/planner.js – date-adjustable plan */
  const M = window.MODEL || { exams: [], tq: [], nr: [] }; const TQ = {}; (M.tq || []).forEach(x => { TQ[x.id] = x; });
  C.planOrig = C.plan.slice();
  const AN = window.ANALYSIS || null;
  const ILL = n => (window.ILLUS ? `<div class="ill-wrap" aria-hidden="false">${window.ILLUS.svg(n)}</div>` : '');
  // memory tricks may be stored as {title,x} or as plain text – normalise both
  Object.values(A).forEach(x => { if (x && typeof x.mnemonic === 'string') x.mnemonic = { title: 'Memory trick', x: x.mnemonic }; });
  const KEY = 'vii-prep-v2';
  const main = document.getElementById('main');
  let tick = null;

  /* ------------------------------------------------------------------ icons */
  const I = {
    home: '<path d="M3 11l9-8 9 8"/><path d="M5 10v10h5v-6h4v6h5V10"/>',
    chart: '<path d="M4 20V10M10 20V4M16 20v-7M22 20H2"/>',
    spark: '<path d="M12 3l2 6 6 2-6 2-2 6-2-6-6-2 6-2z"/>',
    book: '<path d="M4 4h6a3 3 0 0 1 3 3v13a2 2 0 0 0-2-2H4z"/><path d="M20 4h-6a3 3 0 0 0-3 3v13a2 2 0 0 1 2-2h7z"/>',
    file: '<path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8z"/><path d="M14 3v5h5M9 13h6M9 17h6"/>',
    bolt: '<path d="M13 2L4 14h7l-1 8 9-12h-7z"/>',
    archive: '<rect x="3" y="4" width="18" height="4" rx="1"/><path d="M5 8v11a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V8M10 12h4"/>',
    search: '<circle cx="11" cy="11" r="7"/><path d="M21 21l-4.3-4.3"/>',
    sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/>',
    moon: '<path d="M21 12.8A9 9 0 1 1 11.2 3a7 7 0 0 0 9.8 9.8z"/>',
    check: '<path d="M20 6L9 17l-5-5"/>',
    checksq: '<rect x="3" y="3" width="18" height="18" rx="4"/><path d="M8 12l3 3 5-6"/>',
    list: '<path d="M8 6h13M8 12h13M8 18h13M3 6h.01M3 12h.01M3 18h.01"/>',
    edit: '<path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4z"/>',
    map: '<circle cx="12" cy="12" r="3"/><circle cx="4" cy="5" r="2"/><circle cx="20" cy="5" r="2"/><circle cx="4" cy="19" r="2"/><circle cx="20" cy="19" r="2"/><path d="M6 6l4 4M18 6l-4 4M6 18l4-4M18 18l-4-4"/>',
    brain: '<path d="M9 4a3 3 0 0 0-3 3 3 3 0 0 0-2 5 3 3 0 0 0 2 5 3 3 0 0 0 3 3 3 3 0 0 0 3-3V7a3 3 0 0 0-3-3z"/><path d="M15 4a3 3 0 0 1 3 3 3 3 0 0 1 2 5 3 3 0 0 1-2 5 3 3 0 0 1-3 3 3 3 0 0 1-3-3"/>',
    cards: '<rect x="3" y="6" width="14" height="14" rx="3"/><path d="M7 2h11a3 3 0 0 1 3 3v11"/>',
    quiz: '<circle cx="12" cy="12" r="9"/><path d="M9.5 9a2.5 2.5 0 1 1 3.5 2.3c-.7.3-1 .9-1 1.7M12 17h.01"/>',
    target: '<circle cx="12" cy="12" r="9"/><circle cx="12" cy="12" r="5"/><circle cx="12" cy="12" r="1"/>',
    clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    play: '<path d="M6 4l14 8-14 8z"/>',
    lock: '<rect x="5" y="11" width="14" height="10" rx="2"/><path d="M8 11V7a4 4 0 0 1 8 0v4"/>',
    trophy: '<path d="M8 21h8M12 17v4M7 4h10v4a5 5 0 0 1-10 0z"/><path d="M17 5h3v2a3 3 0 0 1-3 3M7 5H4v2a3 3 0 0 0 3 3"/>',
    download: '<path d="M12 3v12M7 10l5 5 5-5M5 21h14"/>',
    upload: '<path d="M12 21V9M7 14l5-5 5 5M5 3h14"/>',
    reset: '<path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/>',
    star: '<path d="M12 3l2.7 5.6 6.2.9-4.5 4.4 1 6.1L12 17l-5.5 3 1-6.1L3 9.5l6.2-.9z"/>',
    bulb: '<path d="M9 18h6M10 22h4M12 2a7 7 0 0 0-4 12.7V17h8v-2.3A7 7 0 0 0 12 2z"/>',
    arrowl: '<path d="M15 18l-6-6 6-6"/>', arrowr: '<path d="M9 18l6-6-6-6"/>',
    gear: '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1A1.7 1.7 0 0 0 4.6 9a1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
    flame: '<path d="M12 22a7 7 0 0 0 7-7c0-4-3-6-4-10-2 2-3 4-3 6-1-1-2-2-2-4-3 3-5 5-5 8a7 7 0 0 0 7 7z"/>',
    repeat: '<path d="M17 2l4 4-4 4"/><path d="M3 11V9a3 3 0 0 1 3-3h15M7 22l-4-4 4-4"/><path d="M21 13v2a3 3 0 0 1-3 3H3"/>',
    eye: '<path d="M1 12s4-7 11-7 11 7 11 7-4 7-11 7S1 12 1 12z"/><circle cx="12" cy="12" r="3"/>',
    expand: '<path d="M15 3h6v6M9 21H3v-6M21 3l-7 7M3 21l7-7"/>',
    close: '<path d="M18 6L6 18M6 6l12 12"/>',
    ext: '<path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/><path d="M15 3h6v6M10 14L21 3"/>'
  };
  const ic = (n, cls) => `<svg class="ic ${cls || ''}" viewBox="0 0 24 24" aria-hidden="true">${I[n] || ''}</svg>`;

  /* ------------------------------------------------------------------ storage */
  let memStore = {};
  const sget = k => { try { return localStorage.getItem(k); } catch (e) { return memStore[k] || null; } };
  const sset = (k, v) => { try { localStorage.setItem(k, v); } catch (e) { memStore[k] = v; } };
  function blank() { return { v: 2, theme: 'auto', exam: '', topics: {}, checks: {}, xp: {}, mocks: {}, timers: {}, flash: {}, quiz: {}, pyq: {}, days: [], notes: {} }; }
  let S;
  try { S = Object.assign(blank(), JSON.parse(sget(KEY) || '{}')); } catch (e) { S = blank(); }
  // migrate progress from v1 app
  if (!S.migrated) {
    try {
      const o = JSON.parse(sget('vii-prep-v1') || 'null');
      if (o) {
        Object.assign(S.topics, o.topics || {}); Object.assign(S.checks, o.checks || {}); Object.assign(S.mocks, o.mocks || {});
        Object.keys(S.topics).forEach(id => { if (S.topics[id].note) S.notes[id] = S.topics[id].note; });
        if (o.settings) { S.exam = o.settings.exam || ''; S.theme = o.settings.theme || 'auto'; }
      }
    } catch (e) { /* ignore */ }
    S.migrated = 1;
  }
  const save = () => { sset(KEY, JSON.stringify(S)); pushWidget(); };
  /* Android app (v4+): send a small progress summary to the home-screen widgets */
  function pushWidget() {
    if (!window.VIIApp || typeof window.VIIApp.saveProgress !== 'function') return;
    clearTimeout(pushWidget.t);
    pushWidget.t = setTimeout(() => {
      try {
        const o = overall(), li = currentLevel(), day = C.plan[li], per = {};
        SUBJ.forEach(s => { const ids = coreTopics(s); per[s] = [ids.filter(learned).length, ids.length]; });
        window.VIIApp.saveProgress(JSON.stringify({ v: 1, at: new Date().toISOString(), learned: o.learned, total: o.total, pct: o.pct, hyPct: o.hyPct,
          streak: streak(), xp: xpTotal(), rank: rank().name, level: li + 1, levelPct: Math.round(levelPct(day) * 100), due: dueList().length, per, days: S.days.slice(-90) }));
      } catch (e) { /* widgets are optional */ }
    }, 700);
  }
  save();

  /* ------------------------------------------------------------------ helpers */
  const esc = s => String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const pad = n => String(n).padStart(2, '0');
  const iso = d => d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
  const parse = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d); };
  const today = () => iso(new Date());
  const addDays = (s, n) => { const d = parse(s); d.setDate(d.getDate() + n); return iso(d); };
  const diffDays = (a, b) => Math.round((parse(b) - parse(a)) / 864e5);
  const fmt = (s, o) => parse(s).toLocaleDateString('en-IN', o || { weekday: 'short', day: 'numeric', month: 'short' });
  const examDate = () => S.exam || C.exam;
  const PLAN_MIN = '2026-12-12', PLAN_MAX = '2027-01-17';
  function planCfg() {
    if (!S.planCfg || !/^\d{4}-\d\d-\d\d$/.test(S.planCfg.start || '')) { let st = today(); if (st < PLAN_MIN) st = PLAN_MIN; S.planCfg = { mode: 'model', start: st }; sset(KEY, JSON.stringify(S)); }
    return S.planCfg;
  }
  function rebuildPlan() {
    if (!window.PLANNER) return;
    try { const r = window.PLANNER.build(C, M, planCfg()); C.plan = r.plan; C.phaseNames = r.phases; C.planExtra = r.extra; } catch (e) { console.warn('planner', e); C.plan = C.planOrig; }
  }
  rebuildPlan();
  const PHASE_DEF = { 1: 'Learn everything once', 2: 'Write answers from memory', 3: 'Mocks & final revision' };
  const phaseName = p => (C.phaseNames || PHASE_DEF)[p] || PHASE_DEF[p];
  const TQCAT = { SA: 'Short answer', VSA: 'Very short answer', LA: 'Long / short answer' };
  const meNext = () => (M.exams || []).find(e => e.date >= today());
  const T = id => { if (!id) return null; const s = id.split('-')[0]; return C.subjects[s] && C.subjects[s].topics[id]; };
  const subjOf = id => id.split('-')[0];
  const isStat = id => (C.statTopics || []).includes(id);
  const MK = (c, id) => c === 'ESSAY' ? (isStat(id) ? 5 : 15) : ({ SN: 5, SA: 2, MCQ: 1 }[c] || 0);
  const CSH = { ESSAY: 'Essay', SN: 'Short note', SA: 'Short answer', MCQ: 'MCQ', UNK: 'Other' };
  function askedBadge(id, i) {
    const t = T(id), as = t && t.asked && t.asked[i]; if (!as) return '';
    const ks = ['ESSAY', 'SN', 'SA', 'MCQ'].filter(c => as[c]); if (!ks.length) return '';
    return `<span class="asked" title="Past questions that this part answers">${ks.map(c => `${CSH[c]} ×${as[c]} <i>${MK(c, id)}m</i>`).join(' · ')}</span>`;
  }
  function secLink(id, q) {
    const a = A[id]; if (!a || !q.x || !q.x.length || q.x.some(i => !a.sections[i])) return '';
    return `<span class="seclink">${q.x.map(i => `<a href="#/topic/${id}/ans/${i}">→ §${i + 1} ${esc(shortName(a.sections[i].h).slice(0, 38))}</a>`).join(' ')}</span>`;
  }
  function patternTable(id) {
    const t = T(id), p = t.pat || {}; const ks = ['ESSAY', 'SN', 'SA', 'MCQ', 'UNK'].filter(c => p[c]);
    if (!ks.length) return `<p class="small muted">Not asked yet in the ${SUBJ.reduce((x, s) => x + C.subjects[s].papers, 0)} collected papers – it is in the syllabus, so learn the headings once.</p>`;
    return `<div class="tablewrap"><table class="pat"><thead><tr><th>Asked as</th><th>Marks</th><th>Times</th><th>Last</th><th>Typical question</th></tr></thead><tbody>${ks.map(c => `<tr><td><b>${CSH[c]}</b>${p[c].dr ? ' <span class="drdot" title="Asked in DRMGR-ERI">DRMGR</span>' : ''}</td><td class="mono">${c === 'UNK' ? '–' : MK(c, id)}</td><td class="mono">${p[c].n}</td><td class="mono">${p[c].y || '–'}</td><td>${esc(p[c].ex)}</td></tr>`).join('')}</tbody></table></div>`;
  }
  function studyPlanFor(id) {
    const a = A[id], t = T(id); if (!a) return '';
    const whole = ['ESSAY', 'SN', 'SA'].filter(c => t.pat && t.pat[c]).map(c => `${CSH[c]} (${MK(c, id)}m)`).join(', ');
    return `<div class="small" style="margin:6px 0 4px"><b>What to study</b>${whole ? ` – the whole answer is asked as ${whole}` : ''}:</div>` +
      a.sections.map((sc, i) => chk(`s:${id}:${i}`, `<a href="#/topic/${id}/ans/${i}">§${i + 1} ${esc(sc.h)}</a> ${askedBadge(id, i)}`)).join('') +
      (a.defs.length ? `<div class="tiny muted">Start every answer with the definition (${esc(a.defs.map(d => d.by).join(' / '))}).</div>` : '');
  }
  function booksCard(id) {
    const t = T(id), s = subjOf(id), b = (C.books || {})[t.unit], nb = (C.notebooks || {})[s];
    if ((!b || !b.length) && !nb) return '';
    let h = `<div class="card soft"><h3>${ic('book')} Textbooks &amp; NotebookLM Hub</h3><p class="tiny muted" style="margin-top:0">Preview exact textbook diagrams &amp; tables right inside the app, or open your copy in Google Drive.</p>`;
    if (nb) h += `<a class="bookln nb-ln" href="${esc(nb.url)}" target="_blank" rel="noopener noreferrer"><b>${ic('brain')} NotebookLM Hub</b><span>${esc(nb.name)} · Mind Maps &amp; Audio</span>${ic('ext')}</a>`;
    if (b && b.length) {
      h += b.map(x => `<div class="bookln"><div class="bk-meta"><b>${esc(x[0])}</b><span>${esc(x[1])}</span></div><div class="bk-acts"><button class="btn sm pri" data-act="preview" data-id="${esc(x[2])}" data-title="${esc(x[0] + ' – ' + x[1])}" aria-label="Preview ${esc(x[0])} in app">${ic('eye')} Preview</button><a class="btn sm" href="https://drive.google.com/file/d/${esc(x[2])}/view" target="_blank" rel="noopener noreferrer" aria-label="Open ${esc(x[0])} in Drive">${ic('ext')} Drive</a></div></div>`).join('');
    }
    return h + `</div>`;
  }
  function openDrivePreview(fileId, title) {
    const m = document.createElement('div');
    m.className = 'modal viewer-modal';
    m.setAttribute('role', 'dialog');
    m.setAttribute('aria-modal', 'true');
    m.setAttribute('aria-label', title || 'Textbook preview');
    m.innerHTML = `<div class="viewer-box"><div class="viewer-head"><b class="viewer-title">${esc(title || 'Textbook Preview')}</b><div class="row" style="gap:6px;flex-wrap:nowrap"><a class="btn sm" href="https://drive.google.com/file/d/${esc(fileId)}/view" target="_blank" rel="noopener noreferrer">${ic('ext')} Drive</a><button class="iconbtn" data-act="closemodal" aria-label="Close preview">${ic('close')}</button></div></div><div class="viewer-body"><iframe src="https://drive.google.com/file/d/${esc(fileId)}/preview" title="${esc(title || 'Textbook PDF')}" allow="autoplay" loading="lazy"></iframe></div></div>`;
    document.body.appendChild(m);
    const closeBtn = m.querySelector('[data-act=closemodal]');
    if (closeBtn) closeBtn.focus();
  }
  function openDocPreview(docId, title) {
    const m = document.createElement('div');
    m.className = 'modal viewer-modal';
    m.setAttribute('role', 'dialog');
    m.setAttribute('aria-modal', 'true');
    m.setAttribute('aria-label', title || 'Answer Doc preview');
    m.innerHTML = `<div class="viewer-box"><div class="viewer-head"><b class="viewer-title">${esc(title || 'Structured Answer Doc')}</b><div class="row" style="gap:6px;flex-wrap:nowrap"><a class="btn sm" href="https://docs.google.com/document/d/${esc(docId)}/edit" target="_blank" rel="noopener noreferrer">${ic('ext')} Google Docs</a><button class="iconbtn" data-act="closemodal" aria-label="Close preview">${ic('close')}</button></div></div><div class="viewer-body"><iframe src="https://docs.google.com/document/d/${esc(docId)}/preview" title="${esc(title || 'Structured Answer Doc')}" allow="autoplay" loading="lazy"></iframe></div></div>`;
    document.body.appendChild(m);
    const closeBtn = m.querySelector('[data-act=closemodal]');
    if (closeBtn) closeBtn.focus();
  }
  function answerDocsCard(id) {
    const s = subjOf(id), docs = (C.answerDocs || {})[s];
    if (!docs || !docs.length) return '';
    return `<div class="card soft"><h3>${ic('file')} Linked Structured Answer Google Docs</h3><p class="tiny muted" style="margin-top:0">Preview your numbered textbook answer guide right inside the app, or open and edit it in Google Docs.</p>` +
      docs.map(d => `<div class="bookln"><div class="bk-meta"><b>${esc(d.title)} <span class="doc-tag">${esc(d.tag || 'Docs')}</span></b><span>${esc(d.sub || '')}</span></div><div class="bk-acts"><button class="btn sm pri" data-act="docpreview" data-id="${esc(d.id)}" data-title="${esc(d.title)}" aria-label="Preview ${esc(d.title)} in app">${ic('eye')} Preview</button><a class="btn sm" href="https://docs.google.com/document/d/${esc(d.id)}/edit" target="_blank" rel="noopener noreferrer" aria-label="Open ${esc(d.title)} in Google Docs">${ic('ext')} Docs</a></div></div>`).join('') +
      `</div>`;
  }
  function openFullMindmap(id) {
    const t = T(id); if (!t || !A[id]) return;
    const m = document.createElement('div');
    m.className = 'modal viewer-modal';
    m.setAttribute('role', 'dialog');
    m.setAttribute('aria-modal', 'true');
    m.setAttribute('aria-label', 'Fullscreen mind map: ' + t.name);
    m.innerHTML = `<div class="viewer-box"><div class="viewer-head"><b class="viewer-title">${ic('map')} ${esc(shortName(t.name))} – Mind Map</b><button class="iconbtn" data-act="closemodal" aria-label="Close mind map">${ic('close')}</button></div><div class="viewer-body map-full">${mindmap(id, true)}</div></div>`;
    document.body.appendChild(m);
    const closeBtn = m.querySelector('[data-act=closemodal]');
    if (closeBtn) closeBtn.focus();
  }
  function todaysPyqs(id) {
    const t = T(id); let h = '';
    ['ESSAY', 'SN', 'SA', 'MCQ'].forEach(c => { const qs = (t.q[c] || []).slice(0, c === 'MCQ' ? 3 : 6); if (!qs.length) return;
      h += `<div class="tiny muted" style="margin-top:8px;font-weight:800">${CSH[c].toUpperCase()} · ${MK(c, id)} MARKS · ${t.q[c].length} question${t.q[c].length > 1 ? 's' : ''}</div>` +
        qs.map(q => `<div class="qitem ${q.d ? 'dr' : ''}">${esc(q.t)}${q.c > 1 ? `<span class="rep">×${q.c}</span>` : ''}<div class="meta">${esc((q.s || []).slice(0, 3).join(' · '))} ${secLink(id, q)} ${A[id] ? `<button class="btn sm pri" style="margin-left:6px;padding:2px 8px;font-size:.72rem" data-act="open-q-ans" data-tid="${id}" data-q="${esc(q.t)}" data-cat="${esc(CATN[c] || c)}" data-src="Daily Study Level">Full Answer</button>` : ''}</div></div>`).join(''); });
    return h || '<p class="small muted">No past questions on this topic yet.</p>';
  }
  const initials = s => s.replace(/\(.*?\)/g, '').split(/[\s/–&,-]+/).filter(w => /^[A-Za-z]/.test(w) && !/^(of|and|the|in|&)$/i.test(w)).slice(0, 2).map(w => w[0].toUpperCase()).join('') || '•';
  const shortName = n => n.split(' (')[0];
  const starHtml = st => st && st !== '·' ? `<span class="stars" aria-label="priority ${st.length} of 3">${st}</span>` : '';
  const subjChip = s => `<span class="subj s-${s}">${esc(SHORT[s])}</span>`;
  function toast(m) { const t = document.getElementById('toast'); t.textContent = m; t.classList.add('on'); clearTimeout(t._h); t._h = setTimeout(() => t.classList.remove('on'), 1900); }
  function hashSeed(str) { let h = 2166136261; for (let i = 0; i < str.length; i++) { h ^= str.charCodeAt(i); h = Math.imul(h, 16777619); } return h >>> 0; }
  function shuffle(arr, seed) { const a = arr.slice(); let s = seed || 1; for (let i = a.length - 1; i > 0; i--) { s = (Math.imul(s, 1103515245) + 12345) >>> 0; const j = s % (i + 1); [a[i], a[j]] = [a[j], a[i]]; } return a; }
  function wrapText(t, n) { const words = String(t).split(/\s+/); const lines = []; let cur = ''; words.forEach(w => { if ((cur + ' ' + w).trim().length > n && cur) { lines.push(cur); cur = w; } else cur = (cur + ' ' + w).trim(); }); if (cur) lines.push(cur); return lines; }

  /* ------------------------------------------------------------------ XP, streak, ranks */
  const RANKS = [[0, 'Fresher'], [200, 'Learner'], [600, 'Achiever'], [1200, 'Scholar'], [2200, 'Expert'], [3500, 'Topper']];
  const xpTotal = () => Object.values(S.xp).reduce((a, b) => a + b, 0);
  function rank() { const x = xpTotal(); let r = RANKS[0], nx = null; RANKS.forEach((k, i) => { if (x >= k[0]) { r = k; nx = RANKS[i + 1] || null; } }); return { name: r[1], at: r[0], next: nx, xp: x }; }
  function award(key, pts, quiet) {
    if (S.xp[key]) return false;
    S.xp[key] = pts;
    const t = today(); if (!S.days.includes(t)) S.days.push(t);
    save(); if (!quiet) toast(`+${pts} XP`);
    return true;
  }
  function unaward(key) { if (S.xp[key]) { delete S.xp[key]; save(); } }
  function streak() { let n = 0, d = today(); if (!S.days.includes(d)) d = addDays(d, -1); while (S.days.includes(d)) { n++; d = addDays(d, -1); } return n; }

  /* ------------------------------------------------------------------ topic progress (1-3-7) */
  const tst = id => S.topics[id] || (S.topics[id] = {});
  const learned = id => !!(S.topics[id] && S.topics[id].learned);
  const tstatus = id => { const t = S.topics[id]; if (!t || !t.learned) return ''; return (t.rev || []).length ? 'revised' : 'learned'; };
  function nextDue(id) { const t = S.topics[id]; if (!t || !t.learned) return null; const r = (t.rev || []).length; if (r >= 3) return null; return addDays(t.learned, [1, 3, 7][r]); }
  function setLearned(id, on) { const t = tst(id); if (on) { t.learned = t.learned || today(); award('L:' + id, 20); } else { delete t.learned; t.rev = []; unaward('L:' + id); } save(); }
  function revise(id) { const t = tst(id); if (!t.learned) { t.learned = today(); award('L:' + id, 20, true); } (t.rev = t.rev || []).push(today()); award('R:' + id + ':' + t.rev.length, 10); save(); }
  const allTopics = s => Object.keys(C.subjects[s].topics).filter(id => !T(id).unit.startsWith('Unclassified'));
  const coreTopics = s => allTopics(s).filter(id => !T(id).legacy);
  function overall() {
    const ids = SUBJ.flatMap(coreTopics); const l = ids.filter(learned).length;
    const hy = ids.filter(id => T(id).star === '★★★'); const hyl = hy.filter(learned).length;
    return { total: ids.length, learned: l, pct: ids.length ? Math.round(l / ids.length * 100) : 0, hy: hy.length, hyl, hyPct: hy.length ? Math.round(hyl / hy.length * 100) : 0 };
  }

  /* ------------------------------------------------------------------ levels */
  const levelIdx = date => C.plan.findIndex(d => d.date === date);
  function levelMCQs(tids) { const out = []; tids.forEach(id => ((A[id] || {}).mcq || []).forEach((m, i) => out.push(Object.assign({ tid: id, k: id + ':' + i }, m)))); return out; }
  function levelCards(tids) { const out = []; tids.forEach(id => ((A[id] || {}).recall || []).forEach((r, i) => out.push({ q: r[0], a: r[1], tid: id, k: id + ':' + i }))); return out; }
  function practiceQs(tids) {
    const out = [];
    tids.forEach(id => { const t = T(id); const qs = [].concat((t.q.ESSAY || []).slice(0, 1), (t.q.SN || []).slice(0, 2)).slice(0, 2); qs.forEach(q => out.push({ t: q.t, c: q.c, tid: id })); });
    return out;
  }
  function weekTopics(date) { const out = []; C.plan.forEach(d => { if (d.kind === 'study' && d.date < date && diffDays(d.date, date) <= 7) d.blocks.forEach(b => b.topics.forEach(t => out.push(t))); }); return out; }
  function dayTopics(day) {
    if (day.kind === 'study') return day.blocks.flatMap(b => b.topics);
    if (day.kind === 'answer') { const s = new Set(); day.blocks.forEach(b => [...b.essays, ...b.notes].forEach(q => q.tid && s.add(q.tid))); return [...s]; }
    if (day.kind === 'review') return weekTopics(day.date);
    return [];
  }
  function levelItems(day) {
    const k = day.date, items = [];
    const tids = dayTopics(day);
    if (day.kind === 'study') {
      tids.forEach(id => items.push(learned(id)));
      items.push(!!S.checks['b:' + k]);
      if (levelCards(tids).length) items.push(!!S.checks['f:' + k]);
      if (levelMCQs(tids).length) items.push(quizDone('L' + k, levelMCQs(tids).length));
      practiceQs(tids).forEach((q, i) => items.push(!!S.checks['p:' + k + ':' + i]));
      (day.tq || []).forEach(id => items.push(!!S.checks['tq:' + id]));
    } else if (day.kind === 'mexam') {
      items.push(!!S.checks[`d:${k}:am`]); items.push(!!S.checks[`d:${k}:main`]); if (day.next) items.push(!!S.checks[`d:${k}:pm`]);
    } else if (day.kind === 'tqrev') {
      items.push(!!S.checks[`d:${k}:sa`]); items.push(!!S.checks[`d:${k}:vsa`]);
    } else if (day.kind === 'answer') {
      day.blocks.forEach((b, bi) => { b.essays.forEach((q, i) => items.push(!!S.checks[`w:${k}:${bi}:e${i}`])); b.notes.forEach((q, i) => items.push(!!S.checks[`w:${k}:${bi}:n${i}`])); if (b.extra) items.push(!!S.checks[`w:${k}:${bi}:x`]); });
      if (levelMCQs(tids).length) items.push(quizDone('L' + k, Math.min(15, levelMCQs(tids).length)));
    } else if (day.kind === 'review') {
      items.push(!!S.checks['f:' + k]); items.push(!!S.checks['b:' + k]);
      if (levelMCQs(tids).length) items.push(quizDone('L' + k, Math.min(15, levelMCQs(tids).length)));
    } else if (day.kind === 'mock') {
      items.push(!!(S.mocks[day.mock] && S.mocks[day.mock].done));
    } else {
      items.push(!!S.checks[`d:${k}:main`]);
    }
    items.push(!!S.checks[`d:${k}:recall`]);
    return items;
  }
  function levelPct(day) { const it = levelItems(day); return it.length ? it.filter(Boolean).length / it.length : 0; }
  function currentLevel() { const t = today(); if (t < C.plan[0].date) return 0; const i = levelIdx(t); return i >= 0 ? i : C.plan.length - 1; }
  function quizDone(key, n) { const q = S.quiz[key]; return !!q && Object.keys(q).length >= n; }
  function checkLevelComplete(day) {
    if (levelPct(day) >= 0.999 && !S.checks['lc:' + day.date]) {
      S.checks['lc:' + day.date] = 1; award('LC:' + day.date, 50, true); save();
      celebrate(`Level ${levelIdx(day.date) + 1} complete!`, `+50 XP · ${rank().name} rank · keep the streak alive 🔥`);
    }
  }

  /* ------------------------------------------------------------------ celebrations */
  function celebrate(title, sub) {
    const reduce = window.matchMedia && matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (!reduce) {
      const c = document.createElement('div'); c.className = 'confetti';
      const cols = ['#7C3AED', '#EC4899', '#F59E0B', '#10B981', '#3B82F6', '#F43F5E'];
      for (let i = 0; i < 70; i++) { const p = document.createElement('i'); p.style.left = Math.random() * 100 + 'vw'; p.style.background = cols[i % cols.length]; p.style.animationDelay = Math.random() * .6 + 's'; p.style.animationDuration = 1.2 + Math.random() * 1.2 + 's'; c.appendChild(p); }
      document.body.appendChild(c); setTimeout(() => c.remove(), 3200);
    }
    const m = document.createElement('div'); m.className = 'modal'; m.setAttribute('role', 'dialog'); m.setAttribute('aria-modal', 'true');
    m.innerHTML = `<div class="box"><div class="big">🏆</div><h2 style="margin:.5rem 0">${esc(title)}</h2><p class="muted">${esc(sub)}</p><button class="btn pri block" data-act="closemodal">Continue</button></div>`;
    document.body.appendChild(m); m.querySelector('button').focus();
  }

  /* ------------------------------------------------------------------ top bar + nav */
  const TABS = [['home', 'Home', 'home'], ['syllabus', 'Study', 'book'], ['predict', 'Predict', 'target'], ['pyq', 'PYQs', 'file'], ['sprint', 'Plan', 'bolt']];
  function renderChrome(tab) {
    const dark = document.documentElement.dataset.theme === 'dark';
    document.getElementById('topActions').innerHTML =
      `<span class="pill" title="Study streak">🔥 ${streak()}</span><span class="pill xp hide-xs" title="Total XP">${ic('star')} ${xpTotal()} XP</span>
       <a class="iconbtn" href="#/search" aria-label="Search">${ic('search')}</a>
       <button class="iconbtn" data-act="theme" aria-label="Switch to ${dark ? 'light' : 'dark'} theme">${ic(dark ? 'sun' : 'moon')}</button>`;
    document.getElementById('nav').innerHTML = TABS.map(([k, l, icn]) => `<button role="tab" aria-selected="${k === tab}" data-go="#/${k}"><span class="bub">${ic(icn)}</span><span>${l}</span></button>`).join('');
  }

  /* ------------------------------------------------------------------ HOME */
  const QUOTES = ['Small daily wins beat last-minute marathons.', 'Write the headings first – the points follow.', 'You don\'t have to be great to start, but you have to start to be great.', 'One level a day = the whole syllabus by exam day.', 'Recall, don\'t re-read. Your brain grows when it struggles a little.', 'Discipline is choosing what you want most over what you want now.', 'Every ★★★ topic you finish is marks in the bank.'];
  function motivation(p) {
    if (p === 0) return 'Day one is the most important day. Open today\'s level and finish just the first topic – momentum will do the rest.';
    if (p < 25) return 'Great start! You\'re building the habit. Keep the streak alive – one level a day.';
    if (p < 50) return 'A quarter done! Your future self in the exam hall is thanking you.';
    if (p < 75) return 'More than halfway! Now start writing answers from memory – that is where marks come from.';
    if (p < 100) return 'The finish line is in sight. Revise ★★★ topics and do the mocks under time.';
    return 'Whole syllabus covered! Keep revising with flashcards and mocks till the exam. You\'ve got this! 🎓';
  }
  function ringSvg(p, size, stroke, col) {
    const r = (size - stroke) / 2, c = 2 * Math.PI * r, off = c * (1 - p / 100);
    return `<svg width="${size}" height="${size}" viewBox="0 0 ${size} ${size}" aria-hidden="true"><circle cx="${size / 2}" cy="${size / 2}" r="${r}" stroke="rgba(255,255,255,.25)" stroke-width="${stroke}" fill="none"/><circle cx="${size / 2}" cy="${size / 2}" r="${r}" stroke="${col || '#fff'}" stroke-width="${stroke}" fill="none" stroke-linecap="round" stroke-dasharray="${c.toFixed(1)}" stroke-dashoffset="${off.toFixed(1)}"/></svg>`;
  }
  /* ------------------------------------------------------------------ MODEL EXAM: teacher's questions, plan chooser, timetable */
  function tqItem(x) {
    if (!x) return '';
    const on = !!S.checks['tq:' + x.id], main = x.tids.find(t => A[t]) || x.tids[0], ex = (M.exams || []).find(e => e.subj === x.s);
    const asked = x.n ? `<span class="chip ${x.n >= 5 ? 'hot' : 'ok'}" title="Past-paper questions on this same point, counted across all collected papers">${x.n}× in past papers</span>` : `<span class="chip">Not in past papers</span>`;
    const secs = Object.entries(x.sec || {}).flatMap(([tid, is]) => A[tid] ? is.filter(i => A[tid].sections[i]).map(i => `<a href="#/topic/${tid}/ans/${i}">→ §${i + 1} ${esc(shortName(A[tid].sections[i].h).slice(0, 42))}</a>`) : []).join(' ');
    const topics = x.tids.filter(T).map(tid => `<a class="chip br" href="#/topic/${tid}">${esc(shortName(T(tid).name).slice(0, 36))}</a>`).join('');
    const pyq = (x.pyq || []).length ? `<details class="tq-more"><summary>${ic('file')} How it was asked in past papers</summary>${x.pyq.map(q => `<div class="qitem ${q.d ? 'dr' : ''}">${esc(q.t)}${q.c > 1 ? `<span class="rep">×${q.c}</span>` : ''}<div class="meta">${esc(CSH[q.cat] || q.cat)} · ${esc((q.src || []).join(' · '))}</div></div>`).join('')}</details>` : '';
    const ans = x.a ? `<details class="tq-more tq-ans"><summary>${ic('bulb')} Quick answer (write this in 2–3 lines)</summary><p class="small" style="margin:6px 0 2px">${esc(x.a)}</p></details>` : '';
    const full = A[main] ? `<button class="btn sm pri" data-act="open-q-ans" data-tid="${main}" data-q="${esc(x.q)}" data-cat="${esc("Teacher's question · " + TQCAT[x.cat])}" data-src="${esc('Revision exam' + (ex ? ' · ' + fmt(ex.date) : ''))}">${ic('book')} Full answer</button>` : '';
    return `<div class="tq ${on ? 'done' : ''}"><label class="chk ${on ? 'done' : ''}"><input type="checkbox" data-key="tq:${x.id}" data-xp="${x.cat === 'VSA' ? 3 : 6}" ${on ? 'checked' : ''}><span class="tx"><b>${esc(x.q)}</b></span></label>
      <div class="tq-meta">${subjChip(x.s)}<span class="chip">${esc(TQCAT[x.cat])}</span>${asked}</div>${ans}<div class="row tq-links">${full}${topics}</div>${secs ? `<div class="seclink">${secs}</div>` : ''}${pyq}</div>`;
  }
  function tqProgress(s) { const l = (M.tq || []).filter(x => !s || x.s === s); return { done: l.filter(x => S.checks['tq:' + x.id]).length, total: l.length }; }
  function examChip(e, t0) { const dl = diffDays(t0, e.date); const st = dl < 0 ? 'done' : dl === 0 ? 'today' : ''; return `<div class="exam-chip ${st}"><b>${parse(e.date).getDate()}</b><span>${esc(fmt(e.date, { weekday: 'short' }) + ' · ' + fmt(e.date, { month: 'short' }))}</span><i>${esc(e.short || e.subj)}</i><em>${dl < 0 ? 'Done' : dl === 0 ? 'Today' : dl === 1 ? 'Tomorrow' : 'in ' + dl + ' d'}</em></div>`; }
  function examsCard() {
    const t0 = today(); let h = `<div class="card soft exams-card">`;
    if ((M.exams || []).length) h += `<h3>${ic('edit')} Revision (model) exam · ${esc(M.time || '1–3 PM')} · all units</h3><div class="exrow">${M.exams.map(e => examChip(e, t0)).join('')}</div><a class="small" href="#/model/CHN" style="display:inline-block;margin-top:8px">Teacher's questions for these papers →</a>`;
    if (Array.isArray(C.exams) && C.exams.length) h += `<h3 style="margin-top:14px">${ic('clock')} University exam · FN 10 AM – 1 PM</h3><div class="exrow">${C.exams.map(e => examChip(e, t0)).join('')}</div>`;
    return h + `${window.VIIApp ? '<p class="tiny muted" style="margin:8px 0 0">Home-screen widgets: long-press your home screen → Widgets → VII Sem Prep.</p>' : ''}</div>`;
  }
  function planCard() {
    const c = planCfg(), first = C.plan[0], last = C.plan[C.plan.length - 1];
    const opts = [['model', 'Option 1 · Model exam first', "Teacher's questions for the 4–6 Jan revision exam first (CHN II, OBG + top NR topics), then the rest of the syllabus, 3 mocks and the university exams."],
      ['full', 'Option 2 · Original full plan', 'Your original plan: the whole syllabus in the same topic order, re-timed from your start date. The model-exam days stay free for the exam.']];
    return `<div class="card plan-card"><div class="row between"><h3 style="margin:0">${ic('target')} Choose your plan</h3><a class="small" href="#/sprint">See every day →</a></div>
      <div class="plan-opts" role="radiogroup" aria-label="Study plan">${opts.map(([m, t, d]) => `<button class="plan-opt ${c.mode === m ? 'on' : ''}" role="radio" aria-checked="${c.mode === m}" data-act="plan-mode" data-mode="${m}"><b>${c.mode === m ? '✓ ' : ''}${t}</b><span>${d}</span></button>`).join('')}</div>
      <div class="row plan-date"><label for="plan-start"><b>I'm starting on</b></label><input type="date" id="plan-start" min="${PLAN_MIN}" max="${PLAN_MAX}" value="${esc(c.start)}"><span class="tiny muted">${C.plan.length} levels · ${fmt(first.date)} → ${fmt(last.date)}. Change the date any time – the days re-plan themselves; ticked topics stay ticked.</span></div></div>`;
  }
  function vModel(s) {
    s = ['CHN', 'OBG', 'NR'].includes(s) ? s : 'CHN';
    const ex = (M.exams || []).find(e => e.subj === s), list = (M.tq || []).filter(x => x.s === s), pr = tqProgress(s), all = tqProgress();
    let h = `<div class="card"><div class="row" style="align-items:flex-start;flex-wrap:nowrap;gap:14px"><div style="flex:1;min-width:0"><h1>Revision (model) exam</h1><p class="small muted" style="margin-top:0">${esc(M.note || '')}. Your teachers said these questions will come – learn them first. Each one is linked to its answer in the app and to the same question in past university papers.</p></div><div style="width:min(120px,28vw);flex:none">${ILL('model')}</div></div>
      <div class="exrow">${(M.exams || []).map(e => examChip(e, today())).join('')}</div><div class="row between" style="margin-top:10px"><span class="small"><b>${all.done}/${all.total}</b> teacher's questions prepared</span><span class="small muted">${esc(M.time || '')} · all units</span></div><div class="bar" style="margin-top:6px"><i style="width:${all.total ? Math.round(all.done / all.total * 100) : 0}%"></i></div></div>`;
    h += `<div class="seg" role="tablist">${['CHN', 'OBG', 'NR'].map(x => `<button role="tab" aria-selected="${x === s}" data-go="#/model/${x}">${SHORT[x]}${(M.tq || []).some(q => q.s === x) ? ` · ${tqProgress(x).done}/${tqProgress(x).total}` : ''}</button>`).join('')}</div>`;
    if (ex) h += `<p class="small" style="margin:10px 2px">${subjChip(s)} <b>${esc(ex.name)}</b> · ${esc(ex.code)} · ${fmt(ex.date, { weekday: 'long', day: 'numeric', month: 'long' })}, ${esc(M.time || '')}</p>`;
    if (!list.length) {
      h += `<div class="notice">${ic('bulb')} No teacher's list for ${esc(SHORT[s])} yet. Until you get one, these are the topics asked most often in past ${esc(SHORT[s])} papers – learn them in this order.</div>`;
      h += (M.nr || []).filter(T).map(id => tcard(id, true)).join('');
      return h;
    }
    h += `<div class="row between" style="margin:6px 2px"><span class="small"><b>${pr.done}/${pr.total}</b> prepared</span><span class="tiny muted">Tick a question when you can write it without looking</span></div>`;
    ['LA', 'SA', 'VSA'].forEach(c => {
      const qs = list.filter(x => x.cat === c); if (!qs.length) return;
      h += `<div class="sec-title"><h2>${esc(TQCAT[c])}s · ${qs.length}</h2><span class="small muted">${qs.filter(x => x.n).length} asked before in past papers</span></div>` + qs.map(tqItem).join('');
    });
    return h;
  }
  function vHome() {
    const o = overall(), left = Math.max(0, diffDays(today(), examDate())), li = currentLevel(), day = C.plan[li];
    const lp = Math.round(levelPct(day) * 100), rk = rank();
    const hr = new Date().getHours(), hi = hr < 12 ? 'Good morning' : hr < 17 ? 'Good afternoon' : 'Good evening';
    let h = `<section class="hero"><div class="hero-grid"><div class="ring">${ringSvg(o.pct, 128, 10)}<div class="val"><div><b>${o.pct}%</b><br><span>prepared</span></div></div></div>
      <div style="flex:1;min-width:210px"><div class="hi">${hi}</div><h1>${left} days to your first university paper</h1>${meNext() ? `<div class="small" style="font-weight:800;margin:-2px 0 4px">Model exam: ${esc(SHORT[meNext().subj])} ${diffDays(today(), meNext().date) === 0 ? 'today' : 'in ' + diffDays(today(), meNext().date) + ' day' + (diffDays(today(), meNext().date) === 1 ? '' : 's')} (${fmt(meNext().date)}, ${esc(M.time || '')})</div>` : ''}
      <div class="small muted">${o.learned} of ${o.total} syllabus topics learned · ${Object.keys(A).length} topic answers ready · ${AR.length} papers archived</div></div>${ILL('home')}</div>
      <div class="stats3"><div class="stat"><b>${o.learned}/${o.total}</b><span>Topics cleared</span></div><div class="stat"><b>${o.hyPct}%</b><span>High-yield done</span></div><div class="stat"><b>${rk.name}</b><span>${rk.xp} XP${rk.next ? ' · next ' + rk.next[0] : ''}</span></div></div></section>`;
    h += planCard();
    h += `<div class="today-card"><div class="lvl"><div><small>LEVEL</small>${li + 1}</div></div><div class="info"><div class="tiny muted" style="font-weight:800;text-transform:uppercase;letter-spacing:.04em">${today() < C.plan[0].date ? 'Starts ' + fmt(C.plan[0].date) : li === levelIdx(today()) ? 'Today · ' + fmt(day.date) : fmt(day.date)}</div>
      <h2 style="margin:.15rem 0">${esc(levelTitle(day))}</h2><div class="small muted">${esc(levelSummary(day))}</div><div class="bar" style="margin-top:8px"><i style="width:${lp}%"></i></div></div>
      <a class="btn pri" href="#/level/${day.date}">${ic('play')} ${lp ? (lp >= 100 ? 'Review' : 'Continue') : 'Start'} level</a></div>`;
    h += examsCard();
    const due = dueList();
    const tp = tqProgress();
    h += `<div class="tiles">
      <button class="tile hl" data-go="#/predict/CHN"><span class="ti v">${ic('target')}</span><b>Predicted papers</b><span>Priority list, chapter weightage and a full predicted paper for each subject</span></button>
      <button class="tile" data-go="#/model/CHN"><span class="ti p">${ic('edit')}</span><b>Model exam questions</b><span>${tp.done}/${tp.total} teacher's questions prepared</span></button>
      <button class="tile" data-go="#/revise"><span class="ti o">${ic('repeat')}</span><b>Revision due</b><span>${due.length} topic${due.length !== 1 ? 's' : ''} today (1-3-7 rule)</span></button>
      <button class="tile" data-go="#/pyq/OBG/ESSAY"><span class="ti p">${ic('file')}</span><b>PYQ Bank</b><span>${countGroups()} repeated questions · tiers</span></button>
      <button class="tile" data-go="#/syllabus/OBG"><span class="ti g">${ic('book')}</span><b>Syllabus & answers</b><span>Unit → topic → answer</span></button>
      <button class="tile" data-go="#/mocks"><span class="ti b">${ic('edit')}</span><b>Mock papers</b><span>DRMGR-ERI pattern + timer</span></button>
      <button class="tile" data-go="#/archive/OBG"><span class="ti t">${ic('archive')}</span><b>Paper archive</b><span>Year-wise exact questions</span></button>
      <button class="tile" data-go="#/methods"><span class="ti v">${ic('brain')}</span><b>Study methods</b><span>Recall, spacing, mnemonics</span></button></div>`;
    h += `<div class="sec-title"><h2>${ic('map')} Your level path</h2><span class="small muted">${C.plan.filter(d => S.checks['lc:' + d.date]).length}/${C.plan.length} levels</span></div><div class="card path">`;
    [1, 2, 3].forEach(p => {
      const ds = C.plan.filter(d => d.phase === p); if (!ds.length) return;
      h += `<div class="phase-head"><span class="n">${p}</span><div><b>${esc(phaseName(p))}</b><div class="tiny muted">${fmt(ds[0].date)} – ${fmt(ds[ds.length - 1].date)}</div></div></div><div class="nodes">`;
      ds.forEach(d => {
        const i = levelIdx(d.date), pc = levelPct(d), cls = [S.checks['lc:' + d.date] ? 'done' : pc > 0 ? 'part' : '', i === li ? 'cur' : '', i > li && !pc ? 'locked' : '', d.kind === 'mock' || d.kind === 'mexam' ? 'mock' : '', d.kind === 'review' ? 'rest' : ''].join(' ');
        h += `<button class="node ${cls}" data-go="#/level/${d.date}" aria-label="Level ${i + 1}, ${fmt(d.date)}, ${Math.round(pc * 100)}% done"><span class="b">${S.checks['lc:' + d.date] ? '✓' : i > li && !pc ? ic('lock') : i + 1}</span><span class="d">${fmt(d.date, { day: 'numeric', month: 'short' })}</span></button>`;
      });
      h += `</div>`;
    });
    h += `</div>`;
    h += `<div class="sec-title"><h2>${ic('target')} Subjects</h2></div><div class="grid g3">` + SUBJ.map(s => {
      const ids = coreTopics(s), l = ids.filter(learned).length, pc = ids.length ? Math.round(l / ids.length * 100) : 0, ready = ids.filter(id => A[id]).length;
      return `<a class="card s-${s}" href="#/syllabus/${s}" style="color:var(--ink);border-top:5px solid var(--c)"><div class="row between">${subjChip(s)}<span class="mono small">${pc}%</span></div><h3 style="margin:.5rem 0 .2rem">${esc(C.subjects[s].name)}</h3><div class="tiny muted">${C.subjects[s].papers} papers · ${l}/${ids.length} topics · ${ready} answers ready</div><div class="bar" style="margin-top:8px"><i style="width:${pc}%;background:linear-gradient(90deg,var(--c),var(--c2))"></i></div></a>`;
    }).join('') + `</div>`;
    if (C.notebooks && Object.keys(C.notebooks).length) {
      h += `<div class="sec-title"><h2>${ic('brain')} NotebookLM Study Hubs</h2><span class="small muted">AI Mind Maps · Audio · Deep Q&amp;A</span></div><div class="grid g3">` + SUBJ.filter(s => C.notebooks[s]).map(s => {
        const nb = C.notebooks[s];
        return `<a class="card s-${s}" href="${esc(nb.url)}" target="_blank" rel="noopener noreferrer" style="color:var(--ink);border-top:5px solid var(--c)"><div class="row between">${subjChip(s)}${ic('ext')}</div><h3 style="margin:.45rem 0 .2rem">${esc(SHORT[s])} Master Hub</h3><div class="tiny muted">${esc(nb.sources)}</div></a>`;
      }).join('') + `</div>`;
    }
    const pairs = comparePairs().slice(0, 6);
    if (pairs.length) h += `<div class="sec-title"><h2>${ic('list')} Compare & contrast</h2><a class="small" href="#/sprint">See all</a></div><div class="card"><div class="row">` + pairs.map(p => `<a class="chip br" href="#/topic/${p.tid}">${esc(p.title)}</a>`).join('') + `</div></div>`;
    h += `<div class="motivate"><div class="q">“${esc(QUOTES[new Date().getDate() % QUOTES.length])}”</div><p class="small" style="margin-bottom:0">${esc(motivation(o.pct))}</p>
      <div class="foot-actions"><button class="btn sm" data-act="export">${ic('download')} Export progress</button><label class="btn sm">${ic('upload')} Import<input type="file" accept="application/json" id="imp" hidden></label><button class="btn sm" data-act="reset">${ic('reset')} Reset progress</button><a class="btn sm" href="#/settings">${ic('gear')} Settings</a></div></div>`;
    if (!IN_APP && /Android/i.test(navigator.userAgent)) h += `<a class="card soft row" style="text-decoration:none;color:inherit;align-items:center" href="${APK}" rel="noopener">${ic('download')}<span style="flex:1"><b>Get the Android app</b><br><span class="small muted">Own icon, full screen, works offline</span></span>${ic('arrowr')}</a>`;
    return h;
  }
  function levelTitle(d) { return { study: d.title || 'Learn & master', review: 'Weekly review', answer: 'Answer-writing day', mock: 'Full mock exam', revision: d.title, mexam: d.title, tqrev: d.title }[d.kind] || d.title; }
  function levelSummary(d) {
    if (d.kind === 'study') return d.blocks.map(b => `${SHORT[b.subj]}: ${b.topics.length ? b.topics.map(id => shortName(T(id).name).split(' – ')[0]).join(', ') : 'catch-up'}`).join(' · ');
    if (d.kind === 'answer') return d.blocks.map(b => `${SHORT[b.subj]}: ${b.essays.length} essays + ${b.notes.length} notes`).join(' · ');
    if (d.kind === 'review') return 'Flashcards + quiz + headings recall of this week\'s topics';
    if (d.kind === 'mock') return d.title.replace('Full mock – ', '') + ' – 3 hours, exam conditions';
    if (d.kind === 'mexam' || d.kind === 'tqrev') return d.note || '';
    return d.note || '';
  }
  function dueList() { const t = today(), out = []; Object.keys(S.topics).forEach(id => { const d = nextDue(id); if (d && d <= t && T(id)) out.push([id, d]); }); return out.sort((a, b) => a[1] < b[1] ? -1 : 1); }

  /* ------------------------------------------------------------------ LEVEL */
  function tcard(id, withMark) {
    const t = T(id); if (!t) return '';
    const s = subjOf(id), has = !!A[id], done = learned(id);
    return `<div class="tcard s-${s} ${done ? 'done' : ''}"><span class="ini">${esc(initials(t.name))}</span><div class="nm"><a href="#/topic/${id}">${esc(t.name)}</a><div class="row tiny" style="margin-top:2px">${subjChip(s)}${starHtml(t.star)}<span class="muted">${t.n ? t.n + '× asked' : 'syllabus topic'}</span>${has ? '<span class="chip ok">Answer ready</span>' : '<span class="chip">PYQs only</span>'}</div></div>
      ${withMark ? `<button class="mark ${done ? 'on' : ''}" data-act="learn" data-id="${id}" aria-label="${done ? 'Unmark' : 'Mark'} ${esc(t.name)} learned" aria-pressed="${done}">${ic('check')}</button>` : ''}</div>`;
  }
  function chk(key, html, xp) { const on = !!S.checks[key]; return `<label class="chk ${on ? 'done' : ''}"><input type="checkbox" data-key="${key}" ${xp ? `data-xp="${xp}"` : ''} ${on ? 'checked' : ''}><span class="tx">${html}</span></label>`; }
  function vLevel(date) {
    const i = levelIdx(date); if (i < 0) return `<div class="card empty">Level not found. <a href="#/home">Home</a></div>`;
    const d = C.plan[i], k = d.date, pc = Math.round(levelPct(d) * 100), tids = dayTopics(d), li = currentLevel();
    let h = `<section class="lvl-hero"><div class="row between"><span class="chip">Phase ${d.phase} · ${fmt(d.date, { weekday: 'long', day: 'numeric', month: 'long' })}</span><span class="mono">${pc}%</span></div>
      <h1 style="margin:.4rem 0 .2rem">Level ${i + 1} · ${esc(levelTitle(d))}</h1><div class="small muted">${esc(levelSummary(d))}</div><div class="bar" style="margin-top:12px"><i style="width:${pc}%"></i></div></section>`;
    if (i > li && !pc) h += `<div class="notice">${ic('lock')} This is an upcoming level. Finish <a href="#/level/${C.plan[li].date}">Level ${li + 1}</a> first – but you may peek ahead.</div>`;
    h += `<div class="steps">`;
    if (d.kind === 'study') {
      const blocks = d.blocks.map(b => `<div class="small muted" style="margin-top:10px;font-weight:800">${subjChip(b.subj)} Block ${esc(b.slot)}</div>` + (b.topics.length ? b.topics.map(id => tcard(id, true)).join('') : `<p class="small muted">Catch-up slot – finish any pending topics or revise yesterday's.</p>`)).join('');
      const pyqBody = tids.map(id => `<details class="card flat soft" style="margin:8px 0"><summary style="cursor:pointer;font-weight:800">${subjChip(subjOf(id))} ${esc(shortName(T(id).name))} <span class="small muted">· asked ${T(id).n}×</span></summary>${patternTable(id)}${studyPlanFor(id)}<div class="small" style="margin-top:10px"><b>Past questions</b> (tap → § to jump to the part of the answer):</div>${todaysPyqs(id)}<a class="small" href="#/topic/${id}/pyq">All PYQs of this topic →</a></details>`).join('');
      if (d.tq && d.tq.length) h += step(d.tq.every(id => S.checks['tq:' + id]), `${ic('edit')} Teacher's questions in today's topics (${d.tq.length})`, 'Your teachers gave these for the revision (model) exam. Learn these parts of today\'s topics first, then tick each question you can write without looking.', d.tq.map(id => tqItem(TQ[id])).join(''));
      h += step(false, "Today's past questions & what to study", 'For each topic: how it is asked and for how many marks, a checklist of answer parts (with the marks each part has earned in past papers), and every past question linked to the part that answers it.', pyqBody);
      h += step(tids.every(learned), 'Learn the topics', 'Open each topic, read the answer heading by heading, look at the mind map, then tick ✓ when you can explain it without looking.', blocks);
      const heads = tids.filter(id => A[id]).map(id => `<details class="card flat soft" style="margin:8px 0"><summary class="small" style="cursor:pointer;font-weight:800">${esc(shortName(T(id).name))} – reveal headings</summary><ol class="ladder">${A[id].sections.map(s => `<li><div>${esc(s.h)}${s.subs.filter(b => b.h).length ? `<small>${s.subs.filter(b => b.h).map(b => esc(b.h)).join(' · ')}</small>` : ''}</div></li>`).join('')}</ol></details>`).join('');
      h += step(!!S.checks['b:' + k], 'Blurt the headings', 'Close the app. On paper, write the main headings and sub-headings of each topic from memory. Then reveal and compare – fill the gaps in red.', heads + chk('b:' + k, '<b>I wrote the headings from memory and checked them</b>', 10));
      const cards = levelCards(tids);
      if (cards.length) h += step(!!S.checks['f:' + k], 'Flashcards', `${cards.length} active-recall cards. Say the answer aloud before flipping.`, `<a class="btn" href="#/flash/${k}">${ic('cards')} Start flashcards</a>`);
      const mc = levelMCQs(tids);
      if (mc.length) h += step(quizDone('L' + k, mc.length), 'Level quiz', `${mc.length} MCQs · +5 XP for each correct answer.`, `<a class="btn" href="#/quiz/${k}">${ic('quiz')} ${S.quiz['L' + k] ? 'Continue' : 'Start'} quiz</a> ${S.quiz['L' + k] ? `<span class="small muted">Score ${quizScore('L' + k, mc)}/${mc.length}</span>` : ''}`);
      const pq = practiceQs(tids);
      if (pq.length) h += step(pq.every((q, j) => S.checks['p:' + k + ':' + j]), 'Write 1 PYQ answer per topic', 'Write it like the exam: definition → headings → points → diagram → conclusion. Then check against the answer.', pq.map((q, j) => chk('p:' + k + ':' + j, `${esc(q.t)}${q.c > 1 ? `<span class="rep">×${q.c}</span>` : ''} <a class="small" href="#/topic/${q.tid}">answer →</a>`, 5)).join(''));
    } else if (d.kind === 'answer') {
      const body = d.blocks.map((b, bi) => `<div class="small muted" style="margin-top:10px;font-weight:800">${subjChip(b.subj)} Block ${esc(b.slot)}</div>` +
        b.essays.map((q, j) => chk(`w:${k}:${bi}:e${j}`, `<b>Essay:</b> ${esc(q.t)}${q.n > 1 ? `<span class="rep">×${q.n}</span>` : ''} ${q.tid ? `<a class="small" href="#/topic/${q.tid}">answer →</a>` : ''}`, 8)).join('') +
        b.notes.map((q, j) => chk(`w:${k}:${bi}:n${j}`, `Short note: ${esc(q.t)}${q.n > 1 ? `<span class="rep">×${q.n}</span>` : ''} ${q.tid ? `<a class="small" href="#/topic/${q.tid}">answer →</a>` : ''}`, 4)).join('') +
        (b.extra ? chk(`w:${k}:${bi}:x`, esc(b.extra), 4) : '')).join('');
      h += step(false, 'Write these answers (timed)', '25–30 min per essay, 8 min per short note. Write first, then open the answer and tick the points you missed.', body);
      const mc = levelMCQs(tids).slice(0, 15);
      if (mc.length) h += step(quizDone('L' + k, mc.length), 'Quick quiz on today\'s topics', `${mc.length} MCQs`, `<a class="btn" href="#/quiz/${k}">${ic('quiz')} Quiz</a>`);
    } else if (d.kind === 'review') {
      h += step(!!S.checks['f:' + k], 'Flashcards of this week', `${levelCards(tids).length} cards from topics learned this week.`, levelCards(tids).length ? `<a class="btn" href="#/flash/${k}">${ic('cards')} Start</a>` : `<p class="small muted">Learn some topics first – cards appear here.</p>` + chk('f:' + k, 'Skip flashcards this week'));
      h += step(!!S.checks['b:' + k], 'Headings recall', 'For every topic of this week, write the headings from memory (5 min each).', tids.map(id => tcard(id, false)).join('') + chk('b:' + k, '<b>Done – headings written and checked</b>', 10));
      const mc = levelMCQs(tids).slice(0, 15);
      if (mc.length) h += step(quizDone('L' + k, mc.length), 'Mini-test', `${mc.length} MCQs`, `<a class="btn" href="#/quiz/${k}">${ic('quiz')} Start mini-test</a>`);
    } else if (d.kind === 'mexam') {
      const ex = (M.exams || []).find(e => e.date === d.date) || {}, mine = (d.tq || []).map(id => TQ[id]).filter(Boolean), nx = d.next;
      const quick = mine.length ? mine.filter(x => x.cat === 'VSA').map(tqItem).join('') + `<details class="tq-more"><summary>${ic('list')} Longer questions (${mine.filter(x => x.cat !== 'VSA').length}) – read the headings only</summary>${mine.filter(x => x.cat !== 'VSA').map(tqItem).join('')}</details>` : (M.nr || []).filter(T).map(id => tcard(id, false)).join('');
      h += step(!!S.checks[`d:${k}:am`], `Morning: rapid revision – ${esc(SHORT[d.subj])}`, mine.length ? 'Say each very short answer aloud, then glance at the headings of the longer questions. No new topics today.' : 'No teacher\'s list for this paper – skim the headings of the most-asked topics.', quick + chk(`d:${k}:am`, '<b>Rapid revision done</b>', 10));
      h += step(!!S.checks[`d:${k}:main`], `Model exam · ${esc(ex.name || SHORT[d.subj])} · ${esc(M.time || '1–3 PM')}`, `${esc(ex.code || '')} · all units. Read every question first, start with the ones you know best, and leave 10 minutes to check.`, chk(`d:${k}:main`, '<b>I wrote the model exam</b>', 30));
      if (nx) { const nl = (M.tq || []).filter(x => x.s === nx); h += step(!!S.checks[`d:${k}:pm`], `Evening: get ready for tomorrow – ${esc(SHORT[nx])}`, nl.length ? `${nl.length} teacher's questions for ${esc(SHORT[nx])}. Go through the ones you have not ticked yet.` : `No teacher's list for ${esc(SHORT[nx])} – revise the most-asked topics.`, `<a class="btn" href="#/model/${nx}">${ic('edit')} Open ${esc(SHORT[nx])} questions</a>` + chk(`d:${k}:pm`, `<b>${esc(SHORT[nx])} revision done</b>`, 10)); }
    } else if (d.kind === 'tqrev') {
      const mine = (d.tq || []).map(id => TQ[id]).filter(Boolean);
      h += step(!!S.checks[`d:${k}:sa`], `Write the headings of all ${mine.filter(x => x.cat !== 'VSA').length} longer questions`, 'For each: definition + 4–6 headings + one diagram or table if it fits. Then open the answer and add what you missed.', mine.filter(x => x.cat !== 'VSA').map(tqItem).join('') + chk(`d:${k}:sa`, '<b>All headings written and checked</b>', 15));
      h += step(!!S.checks[`d:${k}:vsa`], `Say the ${mine.filter(x => x.cat === 'VSA').length} very short answers aloud`, 'Cover the answer, say it, then open the quick answer to check.', mine.filter(x => x.cat === 'VSA').map(tqItem).join('') + chk(`d:${k}:vsa`, '<b>All very short answers done</b>', 15));
    } else if (d.kind === 'mock') {
      const [s, m] = d.mock.split('-'); const r = S.mocks[d.mock] || {};
      h += step(!!r.done, esc(d.title), '3 hours · 75 marks · DRMGR-ERI pattern. Sit like the exam, then correct with the answers.', `<a class="btn pri" href="#/mock/${s}/${m}">${ic('edit')} Open mock paper & timer</a>${r.score ? ` <span class="small">Score ${esc(r.score)}/75</span>` : ''}`);
    } else {
      h += step(!!S.checks[`d:${k}:main`], esc(d.title), esc(d.note || ''), chk(`d:${k}:main`, '<b>Done</b>', 10) + `<div class="row" style="margin-top:8px"><a class="btn sm" href="#/revise">${ic('repeat')} Revision due</a><a class="btn sm" href="#/pyq/OBG/ESSAY">${ic('file')} DRMGR questions</a></div>`);
    }
    h += step(!!S.checks[`d:${k}:recall`], 'Night recall (10–20 min)', 'Before sleep: without notes, say or write today\'s key points. Sleep consolidates what you recall.', chk(`d:${k}:recall`, '<b>Night recall done</b>', 10));
    h += `</div>`;
    const prev = C.plan[i - 1], next = C.plan[i + 1];
    h += `<div class="row between" style="margin-top:14px">${prev ? `<a class="btn sm" href="#/level/${prev.date}">${ic('arrowl')} Level ${i}</a>` : '<span></span>'}${next ? `<a class="btn sm" href="#/level/${next.date}">Level ${i + 2} ${ic('arrowr')}</a>` : ''}</div>`;
    return h;
  }
  function step(done, title, desc, body) { return `<div class="step ${done ? 'done' : ''}"><h3>${title}</h3><p class="small muted" style="margin-top:0">${desc}</p>${body || ''}</div>`; }

  /* ------------------------------------------------------------------ FLASHCARDS & QUIZ (level) */
  let flashState = { key: null, i: 0, flip: false };
  function deckFor(key) {
    if (key.startsWith('t:')) return levelCards([key.slice(2)]);
    if (key === 'due') return levelCards(dueList().map(x => x[0]));
    const d = C.plan[levelIdx(key)]; return d ? levelCards(dayTopics(d)) : [];
  }
  function vFlash(key) {
    const deck = deckFor(key);
    if (flashState.key !== key) flashState = { key, i: 0, flip: false };
    if (!deck.length) return `<div class="card empty">No flashcards yet for these topics.</div>`;
    const back = key.startsWith('t:') ? `#/topic/${key.slice(2)}/mem` : key === 'due' ? '#/revise' : `#/level/${key}`;
    if (flashState.i >= deck.length) {
      const flagKey = key.startsWith('t:') || key === 'due' ? null : 'f:' + key;
      if (flagKey && !S.checks[flagKey]) { S.checks[flagKey] = 1; award('F:' + key, 15, true); save(); }
      const knew = deck.filter(c => S.flash[c.k] === 1).length;
      return `<div class="card" style="text-align:center"><div style="font-size:3rem">🎉</div><h2>Deck complete</h2><p class="muted">You knew ${knew} of ${deck.length} cards. Cards marked "Again" will feel easier tomorrow.</p><div class="row" style="justify-content:center"><button class="btn" data-act="flashrestart">${ic('repeat')} Go again</button><a class="btn pri" href="${back}">Back</a></div></div>`;
    }
    const c = deck[flashState.i], s = subjOf(c.tid);
    return `<div class="row between"><a class="btn sm" href="${back}">${ic('arrowl')} Back</a><span class="mono small">${flashState.i + 1} / ${deck.length}</span></div>
      <div class="bar" style="margin:10px 0"><i style="width:${flashState.i / deck.length * 100}%"></i></div>
      <div class="flash s-${s} ${flashState.flip ? 'flip' : ''}" data-act="flip" role="button" tabindex="0" aria-label="Flip card"><div class="inner"><div class="face front"><span class="tiny muted">${esc(shortName(T(c.tid).name))}</span><b style="margin-top:8px">${esc(c.q)}</b><small>Tap to flip</small></div><div class="face back"><b>${esc(c.a)}</b><small>How did you do?</small></div></div></div>
      <div class="row" style="justify-content:center;gap:12px"><button class="btn" data-act="flashans" data-v="0">${ic('repeat')} Again</button><button class="btn ok" data-act="flashans" data-v="1">${ic('check')} Knew it</button></div>`;
  }
  function quizScore(key, list) { const q = S.quiz[key] || {}; return list.filter((m, i) => q[i] === m.a).length; }
  function mcqHtml(list, key) {
    const st = S.quiz[key] || {};
    return list.map((m, i) => {
      const ans = st[i];
      return `<div class="mcq"><div class="q">${i + 1}. ${esc(m.q)}</div>${m.o.map((o, j) => {
        const cls = ans == null ? '' : j === m.a ? 'right' : j === ans ? 'wrong' : '';
        return `<button class="opt ${cls}" data-act="mcq" data-q="${key}" data-i="${i}" data-j="${j}" ${ans != null ? 'disabled' : ''}><span class="l">${String.fromCharCode(65 + j)}</span><span>${esc(o)}</span>${ans != null && j === m.a ? '<span class="correct-pill">✓ Correct answer</span>' : ''}</button>`;
      }).join('')}${m.tid && ans != null ? `<a class="tiny" href="#/topic/${m.tid}">Review topic →</a>` : ''}</div>`;
    }).join('');
  }
  function vQuiz(date) {
    const d = C.plan[levelIdx(date)]; if (!d) return '';
    let list = levelMCQs(dayTopics(d)); if (d.kind !== 'study') list = list.slice(0, 15);
    const key = 'L' + date, done = Object.keys(S.quiz[key] || {}).length;
    return `<div class="row between"><a class="btn sm" href="#/level/${date}">${ic('arrowl')} Level ${levelIdx(date) + 1}</a><span class="mono small">${quizScore(key, list)}/${list.length} correct · ${done}/${list.length} answered</span></div>
      <h1 style="margin:12px 0 4px">Level quiz</h1><p class="small muted">Pick an answer – you'll see the right one instantly.</p>${mcqHtml(list, key)}
      ${done >= list.length ? `<div class="card" style="text-align:center"><h2>Score: ${quizScore(key, list)}/${list.length}</h2><a class="btn pri" href="#/level/${date}">Back to level</a> <button class="btn" data-act="quizreset" data-q="${key}">Retake</button></div>` : ''}`;
  }

  /* ------------------------------------------------------------------ ANSWER RENDERING */
  function diagFlow(steps) { return `<div class="flow" role="img" aria-label="Flowchart: ${esc(steps.join(' then '))}">${steps.map((s, i) => `${i ? '<span class="ar">→</span>' : ''}<span class="fs">${esc(s)}</span>`).join('')}</div>`; }
  function diagCycle(steps) {
    const n = steps.length, W = 420, cx = W / 2, cy = W / 2, R = 140, bw = 118;
    let g = '';
    for (let i = 0; i < n; i++) {
      const a1 = -Math.PI / 2 + 2 * Math.PI * i / n + 0.32, a2 = -Math.PI / 2 + 2 * Math.PI * (i + 1) / n - 0.32;
      g += `<path d="M${cx + R * Math.cos(a1)},${cy + R * Math.sin(a1)} A${R},${R} 0 0 1 ${cx + R * Math.cos(a2)},${cy + R * Math.sin(a2)}" fill="none" stroke="var(--c)" stroke-width="2.5" marker-end="url(#ah)"/>`;
    }
    steps.forEach((s, i) => {
      const a = -Math.PI / 2 + 2 * Math.PI * i / n, x = cx + R * Math.cos(a), y = cy + R * Math.sin(a);
      const lines = wrapText(s, 15).slice(0, 3), bh = 18 + lines.length * 15;
      g += `<rect x="${x - bw / 2}" y="${y - bh / 2}" width="${bw}" height="${bh}" rx="12" fill="var(--card)" stroke="var(--c)" stroke-width="2"/>` + lines.map((l, j) => `<text x="${x}" y="${y - bh / 2 + 22 + j * 15}" text-anchor="middle" font-size="12.5" font-weight="700" fill="var(--ink)">${esc(l)}</text>`).join('');
    });
    return `<div class="dgm"><svg viewBox="0 0 ${W} ${W}" width="${W}" style="max-width:100%" role="img" aria-label="Cycle: ${esc(steps.join(', '))}"><defs><marker id="ah" viewBox="0 0 10 10" refX="7" refY="5" markerWidth="7" markerHeight="7" orient="auto"><path d="M0,0L10,5L0,10z" fill="var(--c)"/></marker></defs><circle cx="${cx}" cy="${cy}" r="46" fill="var(--cs)"/><text x="${cx}" y="${cy + 4}" text-anchor="middle" font-size="12" font-weight="800" fill="var(--c)">CYCLE</text>${g}</svg></div>`;
  }
  function diagTree(t) { return `<div class="tree"><div class="root">${esc(t.root)}</div><div class="brs">${t.branches.map(b => `<div class="br"><b>${esc(b.name)}</b>${b.kids.map(k => `<span>• ${esc(k)}</span>`).join('')}</div>`).join('')}</div></div>`; }
  function tableHtml(t) {
    const [hd, ...rows] = t.rows;
    const wide = (hd || []).length > 3;
    return `<div class="tbl-title">${ic('list')} ${esc(t.title)}</div><div class="tablewrap"><table class="${wide ? 'wide' : ''}"><thead><tr>${(hd || []).map(c => `<th>${esc(c)}</th>`).join('')}</tr></thead><tbody>${rows.map(r => `<tr>${r.map(c => `<td>${esc(c)}</td>`).join('')}</tr>`).join('')}</tbody></table></div>`;
  }
  function itemsHtml(items) {
    let h = '', pts = [];
    const flush = () => { if (pts.length) { h += `<ul class="pts">${pts.join('')}</ul>`; pts = []; } };
    items.forEach(it => {
      if (it.t === 'pt') { pts.push(`<li class="${it.l ? 'l1' : ''}">${esc(it.x)}</li>`); return; }
      flush();
      if (it.t === 'table') h += tableHtml(it);
      else if (it.t === 'flow') h += diagFlow(it.steps);
      else if (it.t === 'cycle') h += diagCycle(it.steps);
      else if (it.t === 'tree') h += diagTree(it);
      else if (it.t === 'svg' && window.DIAGRAMS && DIAGRAMS[it.k]) h += `<figure class="dgm"><div style="max-width:620px;margin:0 auto">${DIAGRAMS[it.k].svg}</div><figcaption class="cap">${esc(it.cap || DIAGRAMS[it.k].cap)}</figcaption></figure>`;
    });
    flush(); return h;
  }
  function stLinks(r, here) {
    const a = r && r.tid && A[r.tid]; if (!a || !r.sec || !r.sec.length) return '';
    const other = r.tid !== here && T(r.tid) ? shortName(T(r.tid).name).slice(0, 30) + ' ' : '';
    return `<div class="st-links">${r.sec.filter(i => a.sections[i]).map(i => `<a href="#/topic/${r.tid}/ans/${i}" onclick="var m=this.closest('.modal');if(m)m.remove()">→ ${esc(other)}§${i + 1} ${esc(a.sections[i].h.slice(0, 48))}</a>`).join('')}</div>`;
  }
  function answerHtml(id, qContext) {
    const a = A[id];
    if (!a) return '<div class="notice">Structured answer not found for this topic.</div>';
    let h = '';
    if (qContext && qContext.q) {
      h += `<div class="q-exact-banner"><div class="row between" style="margin-bottom:4px"><span class="chip pri">${esc(qContext.cat || 'University Exam Question')}</span>${qContext.src ? `<span class="tiny muted">${esc(qContext.src)}</span>` : ''}</div><div class="q-exact-text"><b>Question:</b> ${esc(qContext.q)}</div></div>`;
    }
    if (a.ref) h += `<div class="refbar">${ic('book')} <span><b>Standard References:</b> ${esc(a.ref)}</span></div>`;
    if (a.sections && a.sections.length > 1) {
      h += `<div class="synopsis-box"><div class="syn-hd">${ic('list')} <b>Synopsis / Outline Classification</b> <span class="tiny muted">(${a.sections.length} exam sections — tap to jump)</span></div><ol class="syn-list">${a.sections.map((s, i) => `<li><a href="javascript:void(0)" onclick="document.getElementById('sec-${i}')?.scrollIntoView({behavior:'smooth',block:'start'})">${esc(s.h)}</a></li>`).join('')}</ol></div>`;
    }
    if (a.tip) h += `<div class="tip">${ic('bulb')}<div><b>Examiner's tip:</b> ${esc(a.tip)}</div></div>`;
    a.defs.forEach(d => { const gen = /general/i.test(d.by); h += `<div class="defn"><span class="by">${gen ? 'General definition:' : 'According to ' + esc(d.by) + ','}</span> ${esc(d.x)}</div>`; });
    a.sections.forEach((s, i) => {
      h += `<div class="ans-sec" id="sec-${i}"><div class="h"><span class="n">${i + 1}</span><h3>${esc(s.h)}</h3></div>${askedBadge(id, i) ? `<div class="askrow">${askedBadge(id, i)}</div>` : ''}<div class="ans-body">`;
      let subIdx = 0;
      s.subs.forEach(b => { if (b.h) { subIdx++; h += `<div class="subh"><span class="subn">${i + 1}.${subIdx}</span> ${esc(b.h)}</div>`; } h += itemsHtml(b.items); });
      h += `</div></div>`;
    });
    if (a.sections && a.sections.length) {
      const memRows = a.sections.map((s, i) => {
        const subHeads = s.subs.filter(b => b.h).map(b => b.h);
        const keyPts = subHeads.length ? subHeads.slice(0, 4).join(' • ') : s.subs.flatMap(b => b.items.filter(it => it.t === 'pt').map(it => it.x.split(/[:–—(]/)[0].trim())).slice(0, 3).join(' • ');
        return `<li><b>${i + 1}. ${esc(s.h)}</b>${keyPts ? ` — <span class="muted">${esc(keyPts)}</span>` : ''}</li>`;
      }).join('');
      const frame = a.write ? `<div class="mem-frame"><b>Exam Write-Frame:</b> ${esc(a.write)}</div>` : '';
      const mn = a.mnemonic ? `<div class="mem-frame"><b>Memory Hook:</b> ${a.mnemonic.title && a.mnemonic.title !== 'Memory trick' ? '<b>' + esc(a.mnemonic.title) + '</b> – ' : ''}${esc(a.mnemonic.x || '')}</div>` : '';
      h += `<details class="mem-outline"><summary>${ic('bolt')} Master Memorization Outline (Rapid Exam Recall)</summary><div class="mem-body"><ol class="mem-list">${memRows}</ol>${mn}${frame}</div></details>`;
    }
    if (a.diagramPrompt) {
      h += `<div class="acad-card diag-prompt-card"><div class="row between"><h4>🎨 Diagram Prompt for Illustration</h4><button class="btn sm" data-act="copy-prompt" data-text="${esc(a.diagramPrompt)}">Copy prompt</button></div><p class="small" style="margin:6px 0 0;line-height:1.55">${esc(a.diagramPrompt)}</p></div>`;
    }
    if (a.summaryTable && a.summaryTable.length) {
      h += `<details class="acad-card summary-tbl-card" open><summary>📋 Final Answer Summary Table (${a.summaryTable.length} Exam Questions)</summary><div class="tblwrap" style="margin-top:8px"><table class="tbl"><thead><tr><th class="st-qno">Q. No.</th><th>Question &amp; Correct Answer (Point Form)</th></tr></thead><tbody>${a.summaryTable.map(r => `<tr><td class="st-qno"><b>${esc(r.qno)}</b></td><td><div style="font-weight:700;margin-bottom:2px">${esc(r.q)}</div><div class="small muted">${esc(r.ans)}</div>${stLinks(r, id)}</td></tr>`).join('')}</tbody></table></div></details>`;
    }
    if (a.outline && a.outline.length) {
      h += `<details class="acad-card outline-card"><summary>🕸️ Outline for Memorization (Spider / Mind-Map Hierarchy)</summary><pre class="outline-pre">${esc(a.outline.join('\n'))}</pre></details>`;
    }
    if (a.overallVisualPrompt) {
      h += `<div class="acad-card visual3d-card"><div class="row between"><h4>🧊 Prompt for Overall Visual Illustration (3D Integrated Summary)</h4><button class="btn sm" data-act="copy-prompt" data-text="${esc(a.overallVisualPrompt)}">Copy 3D prompt</button></div><p class="small" style="margin:6px 0 0;line-height:1.55">${esc(a.overallVisualPrompt)}</p></div>`;
    }
    return h;
  }
  function confirmModal(msg, onYes) {
    const m = document.createElement('div');
    m.className = 'modal';
    m.innerHTML = `<div class="box" role="dialog" aria-modal="true" style="max-width:420px"><p style="margin:0 0 14px;font-weight:600">${esc(msg)}</p><div class="row" style="justify-content:flex-end;gap:8px"><button class="btn sm" data-c="no">Cancel</button><button class="btn sm pri" data-c="yes">Confirm</button></div></div>`;
    m.addEventListener('click', ev => {
      const btn = ev.target.closest('[data-c]');
      if (!btn) return;
      m.remove();
      if (btn.dataset.c === 'yes') { onYes(); rerender(); }
    });
    document.body.appendChild(m);
  }
  function openQuestionAnswer(tid, qText, catLabel, srcLabel) {
    const t = T(tid), a = A[tid];
    if (!t || !a) { toast('Answer not available for this item.'); return; }
    const m = document.createElement('div');
    m.className = 'modal q-ans-modal';
    m.innerHTML = `<div class="box q-ans-box" role="dialog" aria-modal="true" aria-label="Structured Exam Answer">
      <div class="q-ans-head row between">
        <div style="min-width:0">
          <div class="row" style="gap:6px">${subjChip(subjOf(tid))}<span class="tiny muted">${esc(t.unit || '')}</span></div>
          <h3 style="margin:4px 0 0;font-size:1.05rem">${esc(shortName(t.name))}</h3>
        </div>
        <div class="row" style="gap:6px;flex-shrink:0">
          <a class="btn sm pri" href="#/topic/${tid}/ans" onclick="this.closest('.modal').remove()">Full Topic Hub →</a>
          <button class="btn sm" onclick="this.closest('.modal').remove()" aria-label="Close">✕ Close</button>
        </div>
      </div>
      <div class="q-ans-scroll">${answerHtml(tid, { q: qText, cat: catLabel, src: srcLabel })}</div>
    </div>`;
    document.body.appendChild(m);
  }
  function pyqQuickPreview(id, q) {
    const a = A[id]; if (!a) return '';
    const si = (q.sec && q.sec.length) ? q.sec[0] : 0;
    const sec = a.sections[si] || a.sections[0];
    const def = (a.defs && a.defs[0]) ? `<p class="tiny" style="margin:4px 0 6px"><b>Definition:</b> ${esc(a.defs[0].x)}</p>` : '';
    const pts = sec ? sec.subs.flatMap(b => b.items.filter(it => it.t === 'pt').map(it => it.x)).slice(0, 5) : [];
    const ptsHtml = pts.length ? `<ul class="pts" style="margin:4px 0">${pts.map(p => `<li class="tiny">${esc(p)}</li>`).join('')}</ul>` : '';
    const frame = a.write ? `<div class="tiny muted" style="margin-top:4px"><b>Exam Frame:</b> ${esc(a.write)}</div>` : '';
    return `<details class="q-ans-prev"><summary>${ic('eye')} Preview Study Answer${sec ? ' (§' + (si + 1) + ' ' + esc(sec.h) + ')' : ''}</summary><div class="q-ans-body">${def}${ptsHtml}${frame}<div style="margin-top:6px"><a class="btn sm pri" href="#/topic/${id}/ans/${si}">Open Full Answer →</a></div></div></details>`;
  }
  function mindmap(id, isFull) {
    const a = A[id], t = T(id); if (!a) return '';
    const secs = a.sections.map(s => {
      let kids = s.subs.filter(b => b.h).map(b => b.h);
      if (!kids.length) kids = s.subs.flatMap(b => b.items.filter(i => i.t === 'pt' && !i.l).map(i => i.x.split(/[–:;(,=]/)[0].trim())).slice(0, 3);
      if (!kids.length) kids = s.subs.flatMap(b => b.items.filter(i => i.t !== 'pt').map(i => i.title || i.root || i.cap || (i.steps ? i.steps.slice(0, 3).join(' → ') : ''))).filter(Boolean).slice(0, 3);
      return { h: s.h, kids: kids.slice(0, 4) };
    });
    const n = secs.length, W = 1100, H = 820, cx = W / 2, cy = H / 2, RX = 250, RY = 250;
    const pal = ['#7C3AED', '#DB2777', '#059669', '#2563EB', '#EA580C', '#0891B2', '#9333EA', '#CA8A04', '#DC2626', '#4F46E5'];
    let g = '';
    secs.forEach((s, i) => {
      const a0 = -Math.PI / 2 + 2 * Math.PI * i / n, x = cx + RX * Math.cos(a0), y = cy + RY * Math.sin(a0) * .9, col = pal[i % pal.length];
      g += `<path d="M${cx},${cy} Q${cx + RX * .55 * Math.cos(a0 + .3)},${cy + RY * .55 * Math.sin(a0 + .3) * .9} ${x},${y}" stroke="${col}" stroke-width="5" fill="none" stroke-linecap="round" opacity=".85"/>`;
      const bw = 156, side = Math.abs(Math.cos(a0)) < .3 ? (i % 2 ? -1 : 1) : Math.sign(Math.cos(a0)), m = s.kids.length;
      s.kids.forEach((k, j) => {
        const kx = x + side * (bw / 2 + 46), ky = y + (j - (m - 1) / 2) * 36 + (Math.abs(Math.cos(a0)) < .3 ? Math.sign(Math.sin(a0)) * 30 : 0);
        g += `<path d="M${x + side * bw / 2},${y} C${x + side * (bw / 2 + 22)},${y} ${kx - side * 24},${ky} ${kx},${ky}" stroke="${col}" stroke-width="2" fill="none" opacity=".65"/><circle cx="${kx}" cy="${ky}" r="5" fill="${col}"/>`;
        const lines = wrapText(k, 24).slice(0, 2), anchor = side > 0 ? 'start' : 'end';
        g += lines.map((l, q) => `<text x="${kx + side * 9}" y="${ky + 4 - (lines.length - 1) * 7 + q * 14}" text-anchor="${anchor}" font-size="12.5" fill="var(--ink2)">${esc(l)}</text>`).join('');
      });
      const lines = wrapText(s.h, 18).slice(0, 3), bh = 16 + lines.length * 17;
      g += `<rect x="${x - bw / 2}" y="${y - bh / 2}" width="${bw}" height="${bh}" rx="14" fill="${col}"/>` + lines.map((l, q) => `<text x="${x}" y="${y - bh / 2 + 21 + q * 17}" text-anchor="middle" font-size="13.5" font-weight="800" fill="#fff">${esc(l)}</text>`).join('');
    });
    const cl = wrapText(shortName(t.name), 16).slice(0, 4), ch = 24 + cl.length * 18;
    g += `<rect x="${cx - 95}" y="${cy - ch / 2}" width="190" height="${ch}" rx="20" fill="url(#mmg)"/>` + cl.map((l, m) => `<text x="${cx}" y="${cy - ch / 2 + 26 + m * 18}" text-anchor="middle" font-size="15" font-weight="900" fill="#fff">${esc(l)}</text>`).join('');
    const fsBtn = isFull ? '' : `<div class="row between" style="margin-bottom:6px"><span class="tiny muted">Scroll/pan horizontally on phone or tap Fullscreen</span><button class="btn sm" data-act="fullmap" data-id="${esc(id)}">${ic('expand')} Fullscreen</button></div>`;
    return `${fsBtn}<div class="dgm mindmap"><svg viewBox="0 0 ${W} ${H}" style="min-width:680px;width:100%" role="img" aria-label="Spider diagram of ${esc(t.name)}"><defs><linearGradient id="mmg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#5B21B6"/><stop offset="1" stop-color="#E1308A"/></linearGradient></defs>${g}</svg><div class="cap">Spider diagram – redraw it from memory: centre → ${n} main headings → sub-points</div></div>`;
  }

  /* ------------------------------------------------------------------ TOPIC PAGE */
  function vTopic(id, tab) {
    const t = T(id); if (!t) return `<div class="card empty">Topic not found. <a href="#/syllabus/OBG">Syllabus</a></div>`;
    const s = subjOf(id), a = A[id], st = S.topics[id] || {}, nd = nextDue(id);
    tab = tab || (a ? 'ans' : 'pyq');
    const planDay = C.plan.find(d => d.kind === 'study' && d.blocks.some(b => b.topics.includes(id)));
    let h = `<div class="s-${s}"><div class="row small" style="margin-bottom:8px"><a href="#/syllabus/${s}">${ic('arrowl')} ${esc(SHORT[s])} syllabus</a></div>
      <section class="t-hero"><div class="th"><div class="row"><span class="chip">${esc(t.unit)}</span>${t.legacy ? '<span class="chip">Older syllabus</span>' : ''}</div><h1>${esc(t.name)}</h1><div class="row"><span class="stars" style="color:#fff">${t.star !== '·' ? t.star : ''}</span>${planDay ? `<a class="chip" href="#/level/${planDay.date}">Level ${levelIdx(planDay.date) + 1} · ${fmt(planDay.date)}</a>` : ''}</div>
      <div class="kpis"><div class="kpi"><b>${t.n}</b><span>times asked</span></div><div class="kpi"><b>${t.e}</b><span>as essay</span></div><div class="kpi"><b>${t.sn}</b><span>short note</span></div><div class="kpi"><b>${t.sa + t.mcq}</b><span>SA / MCQ</span></div><div class="kpi"><b>${t.dr}</b><span>DRMGR-ERI</span></div></div></div>${ILL(s)}</section>
      <div class="row" style="margin-bottom:6px">${st.learned ? `<button class="btn" data-act="unlearn" data-id="${id}">${ic('check')} Learned ${fmt(st.learned)} · undo</button>` : `<button class="btn pri" data-act="learn" data-id="${id}">${ic('check')} Mark learned (+20 XP)</button>`}
      <button class="btn ok" data-act="rev" data-id="${id}">${ic('repeat')} Revised today</button><span class="small muted">${(st.rev || []).length}/3 revisions${nd ? ' · next ' + fmt(nd) : ''}</span></div>
      <div class="tabs-in" role="tablist">${[['ans', 'Answer', 'book'], ['map', 'Mind map', 'map'], ['mem', 'Memorise', 'brain'], ['quiz', 'Quiz', 'quiz'], ['pyq', 'PYQs', 'file']].map(([k, l, icn]) => `<button role="tab" aria-selected="${tab === k}" data-go="#/topic/${id}/${k}">${ic(icn)} ${l}</button>`).join('')}</div>`;
    if (!a && tab !== 'pyq') h += `<div class="notice">${ic('clock')} The structured answer for this topic is being prepared and will appear here automatically after the next update. Meanwhile, study the PYQs and your textbook.</div>`;
    if (tab === 'ans' || tab === 'pyq') h += `<div class="card"><h3>${ic('file')} How this topic is asked</h3>${patternTable(id)}</div>`;
    if (a && tab === 'ans') h += `<div class="card">${answerHtml(id)}</div>${a.write ? `<div class="card soft"><h3>${ic('edit')} How to write it in the exam</h3><p class="small">${esc(a.write)}</p></div>` : ''}`;
    if (a && tab === 'map') h += `<div class="card">${mindmap(id)}</div><div class="card soft small"><b>How to use:</b> look at the map for 2 minutes, close it, redraw it on paper, then compare. Use the colours as memory cues – each branch is one heading of your answer.</div>`;
    if (a && tab === 'mem') {
      h += a.mnemonic ? `<div class="mnemo"><div class="tiny muted" style="font-weight:800">MEMORY TRICK</div><div class="w">${esc(a.mnemonic.title)}</div><p>${esc(a.mnemonic.x)}</p></div>` : '';
      h += `<div class="card"><h3>${ic('list')} Heading ladder – write these first in the exam</h3><ol class="ladder">${a.sections.map(sc => `<li><div><b>${esc(sc.h)}</b>${sc.subs.filter(b => b.h).length ? `<small>${sc.subs.filter(b => b.h).map(b => esc(b.h)).join(' · ')}</small>` : ''}</div></li>`).join('')}</ol></div>`;
      if (a.recall.length) h += `<div class="card"><div class="row between"><h3>${ic('cards')} Recall cards (${a.recall.length})</h3><a class="btn sm pri" href="#/flash/t:${id}">Flip through</a></div>${a.recall.map(r => `<details style="border-top:1px solid var(--line);padding:8px 0"><summary style="cursor:pointer;font-weight:700">${esc(r[0])}</summary><p class="small" style="color:var(--c);font-weight:700">${esc(r[1])}</p></details>`).join('')}</div>`;
      const outlineHtml = a.sections.map((sc, idx) => `<div class="out-sec"><b>${idx + 1}. ${esc(sc.h)}</b>${sc.subs.map(sb => `<div class="out-sub">${sb.h ? `<i>${esc(sb.h)}:</i> ` : ''}${esc(sb.items.filter(i => i.t === 'pt' && !i.l).slice(0, 3).map(i => i.x.split(/[–:;.(]/)[0].trim()).join(' · '))}</div>`).join('')}</div>`).join('');
      h += `<div class="card"><details><summary style="cursor:pointer;font-weight:800">${ic('map')} Full Memorization Outline (Spider-Map Hierarchy)</summary><div class="outline-box" style="margin-top:8px">${outlineHtml}</div></details></div>`;
      h += `<div class="card soft small"><b>3-step memory routine:</b> ① Read once with full attention · ② Close and blurt the heading ladder · ③ Revise on day 1, 3 and 7 (the app reminds you).</div>`;
    }
    if (a && tab === 'quiz') h += a.mcq.length ? `<div class="card"><h3>${ic('quiz')} Topic quiz</h3>${mcqHtml(a.mcq.map(m => Object.assign({ tid: id }, m)), 'T' + id)}<button class="btn sm" data-act="quizreset" data-q="T${id}">${ic('reset')} Reset quiz</button></div>` : '<div class="card empty">No quiz yet.</div>';
    if (tab === 'pyq') {
      let any = false;
      h += CATS.concat([['UNK', 'Other', '']]).map(([c, l]) => {
        const qs = t.q[c]; if (!qs || !qs.length) return ''; any = true;
        return `<div class="card"><div class="row between"><h3>${esc(l)}</h3><span class="cnt">${qs.length}</span></div>${qs.map(q => `<div class="qitem ${q.d ? 'dr' : ''}">${esc(q.t)}${q.c > 1 ? `<span class="rep">×${q.c}</span>` : ''}<div class="meta">${esc((q.s || []).join(' · '))}${q.m ? ` +${q.m}` : ''} ${secLink(id, q)}</div>${pyqQuickPreview(id, q)}</div>`).join('')}</div>`;
      }).join('');
      if (!any) h += `<div class="card empty">Not asked in the collected papers yet – it is in the syllabus, so study it once.</div>`;
      h += `<p class="tiny muted">Yellow = asked in DRMGR-ERI papers. ×N = number of papers that asked it. → § = the part of the answer that covers it.</p>`;
    }
    if (tab === 'ans' || tab === 'pyq') h += answerDocsCard(id) + booksCard(id);
    h += `<div class="card"><h3>${ic('edit')} My notes</h3><textarea data-note="${id}" placeholder="Page numbers, extra points, your own mnemonics…" aria-label="My notes">${esc(S.notes[id] || '')}</textarea><div class="tiny muted">Saved automatically on this device.</div></div></div>`;
    return h;
  }

  /* ------------------------------------------------------------------ SYLLABUS */
  function subjSeg(base, s, extra) { return `<div class="seg" role="tablist">${SUBJ.map(x => `<button role="tab" aria-selected="${x === s}" data-go="#/${base}/${x}${extra || ''}">${SHORT[x]}</button>`).join('')}</div>`; }
  function vSyllabus(s) {
    s = C.subjects[s] ? s : 'OBG';
    const sj = C.subjects[s], ids = coreTopics(s), l = ids.filter(learned).length, ready = ids.filter(id => A[id]).length;
    let h = `<div class="sticky">${subjSeg('syllabus', s)}</div><div class="phead s-${s}"><div class="pt"><div class="eyebrow">${esc(sj.code || '')} · INC 2021 syllabus</div><h1>${esc(sj.name)}</h1><p class="small">${sj.papers} papers analysed · ${sj.nq} questions mapped to topics</p>
      <div class="row small" style="margin-top:8px"><span class="chip ok">${ready}/${ids.length} answers ready</span><span class="chip br">${l}/${ids.length} learned</span><a class="chip" href="#/archive/${s}">Year-wise papers →</a><a class="chip br" href="#/predict/${s}">Predicted paper →</a></div>${s === 'NR' ? `<p class="small muted" style="margin:8px 0 0">DRMGR-ERI NR&S paper: Section A Nursing Research (55 marks: 2×15, 2×5, 3×2, 9 MCQ) + Section B Statistics (20 marks: 2×5, 3×2, 4 MCQ).</p>` : ''}</div>${ILL(s)}</div>`;
    sj.units.forEach(u => {
      if (u.name === 'Unclassified') return;
      const nq = u.topics.reduce((a, id) => a + T(id).n, 0), legacy = u.name.startsWith('Older');
      h += `<details class="unit s-${s}" ${legacy ? '' : 'open'}><summary><span class="ut">${esc(u.name)}${legacy ? ' <span class="chip">lower priority</span>' : ''}</span><span class="chip mono">${nq} PYQs mapped</span></summary><div class="ub">` +
        u.topics.map(id => { const t = T(id); return `<a class="trow" href="#/topic/${id}"><span class="st ${tstatus(id)}"></span><span class="nm"><b>${esc(t.name)}</b><span class="tiny muted">${t.n ? `${t.n}× · E${t.e} · SN${t.sn} · SA${t.sa}${t.dr ? ' · DRMGR ' + t.dr : ''}${t.y1 ? ' · last ' + t.y1 : ''}` : 'not yet asked'}</span></span>${A[id] ? '<span class="chip ok">Answer</span>' : ''}${starHtml(t.star)}</a>`; }).join('') + `</div></details>`;
    });
    return h;
  }

  /* ------------------------------------------------------------------ PYQ BANK */
  let PYQ = null;
  function pyqItems() {
    if (PYQ) return PYQ; PYQ = {};
    SUBJ.forEach(s => { PYQ[s] = {}; CATS.forEach(([c]) => PYQ[s][c] = []); Object.values(C.subjects[s].topics).forEach(t => CATS.forEach(([c]) => (t.q[c] || []).forEach((q, i) => PYQ[s][c].push({ id: `${t.id}~${c}~${i}`, tid: t.id, topic: t.name, t: q.t, c: q.c, s: q.s || [], m: q.m || 0, d: q.d })))); });
    SUBJ.forEach(s => CATS.forEach(([c]) => PYQ[s][c].sort((a, b) => b.c - a.c || (b.d ? 1 : 0) - (a.d ? 1 : 0))));
    return PYQ;
  }
  const countGroups = () => { const P = pyqItems(); return SUBJ.reduce((a, s) => a + CATS.reduce((b, [c]) => b + P[s][c].filter(x => x.c > 1).length, 0), 0); };
  const tierOf = (c, cat) => cat === 'MCQ' ? (c >= 2 ? 1 : 2) : c >= 3 ? 1 : c === 2 ? 2 : 3;
  const TIER_META = { 1: ['Tier 1 · High yield', 'Essays/notes/answers repeated ≥ 3 times · MCQs ≥ 2 – lock these first!'], 2: ['Tier 2 · Medium', 'Asked twice (MCQ: once)'], 3: ['Tier 3 · Emerging', 'Asked once – read after Tiers 1–2'] };
  let pyqUI = { tier: 'all', hide: false, q: '' };
  function vPyq(s, cat) {
    s = C.subjects[s] ? s : 'OBG'; cat = CATS.some(x => x[0] === cat) ? cat : 'ESSAY';
    const all = pyqItems()[s][cat];
    let h = `<div class="sticky">${subjSeg('pyq', s, '/' + cat)}<div class="seg sub" role="tablist" style="margin-top:6px">${CATS.map(([c, l, mk]) => `<button role="tab" aria-selected="${c === cat}" data-go="#/pyq/${s}/${c}">${l} <span class="tiny">(${pyqItems()[s][c].length})</span></button>`).join('')}</div></div>
      <div class="card"><div class="row" style="gap:10px"><div class="searchbox" style="flex:1;min-width:200px">${ic('search')}<input type="search" id="pyqSearch" placeholder="Search questions or topics…" value="${esc(pyqUI.q)}" aria-label="Search questions"></div>
      <label class="switch"><input type="checkbox" id="pyqHide" ${pyqUI.hide ? 'checked' : ''}> Hide completed</label></div>
      <div class="seg" style="margin-top:8px">${['all', 1, 2, 3].map(t => `<button aria-selected="${String(pyqUI.tier) === String(t)}" data-act="tier" data-v="${t}">${t === 'all' ? 'All tiers' : `<span class="chip dot t${t}" style="padding:0;background:none">Tier ${t}</span>`}</button>`).join('')}</div></div><div id="pyqResults">${pyqResults(all, cat)}</div>`;
    return h;
  }
  function pyqResults(all, cat) {
    const q = pyqUI.q.toLowerCase().trim();
    let h = '';
    [1, 2, 3].forEach(tr => {
      if (pyqUI.tier !== 'all' && String(pyqUI.tier) !== String(tr)) return;
      const inTier = all.filter(x => tierOf(x.c, cat) === tr);
      if (!inTier.length) return;
      const done = inTier.filter(x => S.pyq[x.id]).length, pc = Math.round(done / inTier.length * 100);
      let list = inTier.filter(x => !q || x.t.toLowerCase().includes(q) || x.topic.toLowerCase().includes(q));
      if (pyqUI.hide) list = list.filter(x => !S.pyq[x.id]);
      h += `<div class="tier-head"><span class="chip t${tr}">${TIER_META[tr][0]}</span><span class="small muted">${TIER_META[tr][1]}</span><div class="bar ok"><i style="width:${pc}%"></i></div><span class="mono small">${done}/${inTier.length} (${pc}%)</span></div>`;
            const lim = pyqUI.showAll ? list.length : 120;
      const shown = list.slice(0, lim);
      h += shown.length ? `<div class="qgrid">${shown.map(x => {
        const on = !!S.pyq[x.id];
        const catLbl = CATN[cat] || cat;
        const srcLbl = (x.s || []).slice(0, 3).join(' · ');
        return `<article class="qcard t${tr} ${on ? 'done' : ''}"><div class="top"><span class="ini">${esc(initials(x.topic))}</span><div style="min-width:0"><h4>${esc(x.t)}</h4><div class="row" style="margin-top:4px"><span class="rep">×${x.c} repeats</span>${x.d ? '<span class="chip dr">DRMGR</span>' : ''}${A[x.tid] ? '<span class="chip ok">✓ Answered</span>' : ''}</div></div></div>
          <div class="yrs">${esc(x.s.join(' · '))}${x.m ? ' +' + x.m : ''}</div><div class="tiny muted">${esc(shortName(x.topic))}</div>
          ${A[x.tid] ? pyqQuickPreview(x.tid, { t: x.t }) : ''}
          <div class="act"><button class="btn sm pri" data-act="open-q-ans" data-tid="${x.tid}" data-q="${esc(x.t)}" data-cat="${esc(catLbl)}" data-src="${esc('Question Bank · ' + srcLbl)}">${ic('book')} Full Answer</button><a class="btn sm" href="#/topic/${x.tid}">Topic Hub</a><button class="btn sm ${on ? 'ok' : ''}" data-act="pyqdone" data-id="${x.id}" aria-pressed="${on}" aria-label="Mark ${esc(x.t.slice(0, 60))} complete">${ic('check')} ${on ? 'Practised' : 'Mark done'}</button></div></article>`;
      }).join('')}</div>${list.length > lim ? `<div style="margin:10px 0"><button class="btn sm" data-act="pyqshowall">Show all ${list.length} questions (currently showing ${lim})</button></div>` : ''}` : '<p class="small muted">Nothing matches this filter.</p>';
    });
    return h || `<div class="card empty">No questions of this type.</div>`;
  }

  /* ------------------------------------------------------------------ SPRINT */
  function comparePairs() {
    const out = [];
    Object.keys(A).forEach(id => A[id].sections.forEach(s => s.subs.forEach(b => b.items.forEach(it => { if (it.t === 'table' && /\bvs\b|versus|difference|differentiate/i.test(it.title)) out.push({ tid: id, title: it.title }); }))));
    return out;
  }
  function vSprint() {
    const li = currentLevel();
    let h = `<div class="card"><h1>Sprint plan</h1><p class="small muted" style="margin-bottom:0">${C.plan.length} levels from ${fmt(C.plan[0].date)} to ${fmt(C.plan[C.plan.length - 1].date)} · model exam ${fmt((M.exams[0] || {}).date || examDate())}–${fmt((M.exams[M.exams.length - 1] || {}).date || examDate())} · university exam ${fmt(examDate(), { day: 'numeric', month: 'long', year: 'numeric' })} (${Math.max(0, diffDays(today(), examDate()))} days left). Daily blocks: A 07:00–10:00 · B 11:00–14:00 · C 16:00–19:00 · night recall 21:00.</p></div>` + planCard();
    [1, 2, 3].forEach(p => {
      const ds = C.plan.filter(d => d.phase === p); if (!ds.length) return;
      h += `<div class="sec-title"><h2>Phase ${p} · ${esc(phaseName(p))}</h2></div><div class="stepper">`;
      ds.forEach(d => {
        const i = levelIdx(d.date), pc = Math.round(levelPct(d) * 100);
        h += `<div class="si ${S.checks['lc:' + d.date] ? 'done' : ''} ${i === li ? 'cur' : ''}"><span class="num">${i + 1}</span><a class="box" href="#/level/${d.date}"><div class="row between"><b>${fmt(d.date, { weekday: 'short', day: 'numeric', month: 'short' })} — ${esc(levelTitle(d))}</b><span class="mono tiny">${pc}%</span></div><div class="small muted">${esc(levelSummary(d))}</div></a></div>`;
      });
      h += `</div>`;
    });
    if ((C.planExtra || []).length) h += `<div class="sec-title"><h2>${ic('list')} If time permits</h2><span class="small muted">Rarely asked – not in the daily plan</span></div><div class="card"><div class="row">${C.planExtra.filter(T).map(id => `<a class="chip br" href="#/topic/${id}">${subjChip(subjOf(id))} ${esc(shortName(T(id).name).slice(0, 40))}</a>`).join('')}</div></div>`;
    h += `<div class="sec-title"><h2>${ic('edit')} Mock papers</h2><a class="small" href="#/mocks">All mocks →</a></div>`;
    const pairs = comparePairs();
    if (pairs.length) h += `<div class="sec-title"><h2>${ic('list')} Compare & contrast pairs</h2></div><div class="card"><div class="row">${pairs.map(p => `<a class="chip br" href="#/topic/${p.tid}">${esc(p.title)}</a>`).join('')}</div></div>`;
    h += `<div class="card soft small"><b>Exam timetable out?</b> Keep the order, but revise the subject of your first paper on the last two days. Change the countdown date in <a href="#/settings">Settings</a>.</div>`;
    return h;
  }

  /* ------------------------------------------------------------------ MOCKS */
  function buildMock(s, k) {
    const L = C.subjects[s].likely, pat = C.patterns[s], stat = new Set(C.statTopics);
    const used = new Set();
    const pick = (list, n, filt) => { const out = []; let skip = k * n; for (const q of list) { if (!filt(q) || used.has(q.text)) continue; if (skip > 0) { skip--; continue; } out.push(q); used.add(q.text); if (out.length >= n) break; } return out; };
    const allMcq = []; Object.keys(A).filter(id => subjOf(id) === s).forEach(id => A[id].mcq.forEach(m => allMcq.push(Object.assign({ tid: id }, m))));
    const mq = (n, filt) => shuffle(allMcq.filter(m => filt(m.tid)), 97 + k * 31).slice(0, n);
    const isStat = q => stat.has(q.tid), notStat = q => !stat.has(q.tid);
    const ess = (L.ESSAY || []), sn = (L.SN || []), sa = (L.SA || []);
    if (s === 'NR') {
      return [
        [pat[0], pick(ess.concat(sn.filter(q => q.text.length > 45)), 3, notStat)], [pat[1], pick(sn, 3, notStat)], [pat[2], pick(sa, 3, notStat)], [pat[3], mq(9, id => !stat.has(id))],
        [pat[4], pick(sn.concat(ess), 3, isStat)], [pat[5], pick(sa, 3, isStat)], [pat[6], mq(4, id => stat.has(id))]];
    }
    return [[pat[0], pick(ess, 3, () => true)], [pat[1], pick(sn, 6, () => true)], [pat[2], pick(sa, 4, () => true)], [pat[3], mq(12, () => true)]];
  }
  function vMocks() {
    let h = `<div class="card"><h1>Mock papers</h1><p class="small muted" style="margin-bottom:0">Built automatically from the highest-probability questions, in your university's exact pattern. MCQs come from the topic quizzes. New answers added later automatically enrich the mocks.</p></div><div class="grid g3">`;
    SUBJ.forEach(s => [0, 1, 2].forEach(k => {
      const id = `${s}-${k}`, r = S.mocks[id] || {}, d = C.plan.find(p => p.mock === id);
      h += `<a class="card s-${s}" href="#/mock/${s}/${k}" style="color:var(--ink);border-top:5px solid var(--c)">${subjChip(s)}<h3 style="margin:.5rem 0 .2rem">${esc(C.subjects[s].name)} – Mock ${k + 1}</h3><div class="tiny muted">${d ? 'Planned ' + fmt(d.date) + ' · ' : ''}${r.done ? '✓ Done' + (r.score ? ' · ' + esc(r.score) + '/75' : '') : '75 marks · 3 h'}</div></a>`;
    }));
    return h + `</div>`;
  }
  const fmtTime = ms => { ms = Math.max(0, ms); const s = Math.floor(ms / 1000); return `${Math.floor(s / 3600)}:${pad(Math.floor(s % 3600 / 60))}:${pad(s % 60)}`; };
  const timerLeft = id => { const t = S.timers[id] || {}; return 3 * 3600 * 1000 - ((t.used || 0) + (t.run ? Date.now() - t.run : 0)); };
  function vMock(s, k) {
    s = C.subjects[s] ? s : 'OBG'; k = Number(k) || 0; const id = `${s}-${k}`, r = S.mocks[id] || {}, t = S.timers[id] || {};
    const parts = buildMock(s, k);
    let h = `<div class="row small" style="margin-bottom:8px"><a href="#/mocks">${ic('arrowl')} Mocks</a></div><div class="card s-${s}" style="border-top:5px solid var(--c)"><div class="row between"><div>${subjChip(s)}<h1 style="margin:.4rem 0 .1rem">${esc(C.subjects[s].name)} – Mock ${k + 1}</h1><div class="small muted">${esc(C.subjects[s].code || '')} · Time: 3 hours · Max marks: 75 · Draw diagrams wherever necessary</div></div>
      <div style="text-align:right"><div class="timer" id="timer">${fmtTime(timerLeft(id))}</div><div class="row" style="justify-content:flex-end"><button class="btn sm pri" data-act="tstart" data-id="${id}">${t.run ? 'Pause' : t.used ? 'Resume' : 'Start'}</button><button class="btn sm" data-act="treset" data-id="${id}">Reset</button></div></div></div></div>`;
    let lastSec = '';
    parts.forEach(([p, qs]) => {
      const sec = p[0].includes('·') ? p[0].split('·')[0].trim() : '';
      if (sec && sec !== lastSec) { h += `<h2 style="margin:16px 4px 8px">${esc(sec)} – ${sec.endsWith('A') ? 'Nursing Research' : 'Statistics'}</h2>`; lastSec = sec; }
      const isMcq = p[1].includes('MCQ');
      h += `<div class="card"><div class="row between"><h3>${esc(p[0].split('·').pop().trim())} – ${esc(p[1])} (${p[2]} × ${p[3]} = ${p[2] * p[3]} marks)</h3>${qs.length > p[2] ? `<span class="chip">Answer any ${p[2]}</span>` : ''}</div>`;
      if (!qs.length) h += `<p class="small muted">Questions appear here as more topic answers are added.</p>`;
      else if (isMcq) h += mcqHtml(qs, 'M' + id + p[0]);
      else h += `<ol class="q-list">${qs.map(q => `<li>${esc(q.text)} ${q.tid ? `<a class="tiny" href="#/topic/${q.tid}">answer →</a>` : ''}</li>`).join('')}</ol>`;
      h += `</div>`;
    });
    h += `<div class="card"><h3>After the mock</h3><div class="row"><label class="small" for="score">My score /75</label><input id="score" type="number" min="0" max="75" style="width:7rem" data-mockscore="${id}" value="${esc(r.score || '')}"><button class="btn ${r.done ? '' : 'ok'}" data-act="mockdone" data-id="${id}">${r.done ? '✓ Done (undo)' : 'Mark mock done (+40 XP)'}</button></div><p class="small muted" style="margin-bottom:0">Correct it the same evening using the topic answers; add missed points to your notes.</p></div>`;
    return h;
  }

  /* ------------------------------------------------------------------ ARCHIVE */
  function vArchive(s, idx) {
    s = C.subjects[s] ? s : 'OBG';
    const list = AR.map((p, i) => Object.assign({ i }, p)).filter(p => p.s === s).sort((a, b) => ((b.y || 0) * 12 + (b.m ? MONI(b.m) : 0)) - ((a.y || 0) * 12 + (a.m ? MONI(a.m) : 0)));
    if (!list.length) return `<div class="sticky">${subjSeg('archive', s)}</div><div class="card empty">No papers.</div>`;
    const sel = list.find(p => String(p.i) === String(idx)) || list[0];
    let h = `<div class="sticky">${subjSeg('archive', s)}<div class="years" id="years" role="tablist">${list.map(p => `<button class="ychip" role="tab" aria-selected="${p.i === sel.i}" data-go="#/archive/${s}/${p.i}"><b>${p.y || '—'}</b><span>${esc((p.m || '').toUpperCase())} ${esc(p.tag)}${p.t !== 'University' ? ' · ' + esc(p.t.slice(0, 4)) : ''}</span></button>`).join('')}</div></div>`;
    h += `<div class="card"><div class="row"><span class="chip mono">${esc((sel.m ? sel.m + ' ' : '') + (sel.y || 'Year not printed'))}</span><span class="chip br">${esc(sel.u)}</span><span class="chip">${esc(sel.t)}</span>${sel.code ? `<span class="chip mono">${esc(sel.code)}</span>` : ''}</div><h2 style="margin:.5rem 0 0">${esc(C.subjects[s].name)} – ${esc(sel.t)} examination</h2>${sel.id ? `<a class="small" href="https://drive.google.com/file/d/${esc(sel.id)}/view" target="_blank" rel="noopener noreferrer">Open original paper in Drive ↗</a>` : sel.url ? `<a class="small" href="${esc(sel.url)}" target="_blank" rel="noopener noreferrer">${/youtube\.com|youtu\.be/.test(sel.url) ? 'Source video (YouTube) ↗' : 'Original paper on the university website ↗'}</a>` : ''}${sel.src ? `<p class="small muted" style="margin:6px 0 0">${esc(sel.src)}</p>` : ''}</div>`;
    const totalPaperQs = ['ESSAY', 'SN', 'SA', 'MCQ', 'UNK'].reduce((acc, c) => acc + (sel.secs[c] || []).length, 0);
    const ansPaperQs = ['ESSAY', 'SN', 'SA', 'MCQ', 'UNK'].reduce((acc, c) => acc + (sel.secs[c] || []).filter(q => q[1] && A[q[1]]).length, 0);
    h += `<div class="card" style="padding:10px 14px"><div class="row between"><span class="small"><b>Archive Paper Coverage:</b> ${ansPaperQs}/${totalPaperQs} questions linked to full structured exam answers</span><span class="chip ok">${totalPaperQs ? Math.round(ansPaperQs / totalPaperQs * 100) : 100}% Answered</span></div></div>`;
    ['ESSAY', 'SN', 'SA', 'MCQ', 'UNK'].forEach(c => {
      const qs = sel.secs[c] || [];
      if (!qs.length && c === 'UNK') return;
      h += `<div class="card"><div class="row between"><h3>${CATN[c]}</h3><span class="cnt">${qs.length}</span></div>${qs.length ? `<ol class="q-list arch-q-list">${qs.map(q => {
        const tid = q[1];
        const hasA = tid && A[tid];
        const tObj = tid ? T(tid) : null;
        return `<li class="arch-q-item"><div class="arch-q-txt">${esc(q[0])}</div>
          <div class="row" style="margin-top:6px;gap:6px;flex-wrap:wrap">
            ${hasA ? `<button class="btn sm pri" data-act="open-q-ans" data-tid="${tid}" data-q="${esc(q[0])}" data-cat="${esc(CATN[c])}" data-src="${esc('Archive · ' + sel.tag)}">${ic('book')} Full Answer</button>` : ''}
            ${tObj ? `<a class="btn sm" href="#/topic/${tid}/ans">${esc(shortName(tObj.name).slice(0, 38))} →</a>` : ''}
          </div>
          ${hasA ? pyqQuickPreview(tid, { t: q[0] }) : ''}
        </li>`;
      }).join('')}</ol>` : '<p class="small muted">No questions of this type.</p>'}</div>`;
    });
    h += `<p class="tiny muted">Questions were read from scanned papers by OCR and obvious spelling slips were corrected; open the original if a word looks wrong.</p>`;
    return h;
  }
  const MONS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
  const MONI = m => MONS.indexOf(m) + 1;

  /* ------------------------------------------------------------------ REVISE, SEARCH, METHODS, SETTINGS */
  function vRevise() {
    const due = dueList();
    let h = `<div class="card"><h1>${ic('repeat')} Follow-Up &amp; Revision Queue</h1><p class="small muted" style="margin-bottom:0">Spaced repetition (1, 3, 7 days) + interconnected Follow-Up PYQ queue. Tap <b>Full Answer</b> on any topic or pending question to study immediately.</p></div>`;
    if (due.length) {
      h += `<a class="btn pri" href="#/flash/due" style="margin-bottom:12px">${ic('cards')} Flashcards for all due topics</a>`;
      h += due.map(([id, d]) => {
        const r = (S.topics[id].rev || []).length;
        const tObj = T(id);
        return `<div class="rev-row">${tcard(id, false).replace('class="tcard', 'style="flex:1" class="tcard')}<div class="row" style="gap:6px"><button class="btn pri sm" data-act="open-q-ans" data-tid="${id}" data-q="${esc(tObj ? tObj.name : id)}" data-cat="Follow-Up Revision" data-src="Spaced Repetition">${ic('book')} Full Answer</button><button class="btn ok sm rev-btn" data-act="rev" data-id="${id}">${ic('check')} Revised</button></div></div><div class="tiny muted rev-meta">Revision ${r + 1} of 3${d < today() ? ' · overdue' : ''}</div>`;
      }).join('');
    } else {
      h += `<div class="card empty" style="margin-bottom:12px">No spaced-repetition topics overdue today. Review your pending high-yield Follow-Up questions below!</div>`;
    }
    // High-yield Follow-Up Question Queue (top unpractised PYQs across CHN, OBG, NR)
    const followQs = [];
    SUBJ.forEach(s => {
      ['ESSAY', 'SN'].forEach(cat => {
        (pyqItems()[s][cat] || []).filter(x => !S.pyq[x.id] && A[x.tid]).slice(0, 8).forEach(x => {
          followQs.push(Object.assign({ s, cat }, x));
        });
      });
    });
    if (followQs.length) {
      h += `<div class="card"><div class="row between"><h3>🎯 Pending Follow-Up Questions (Unpractised High-Yield PYQs)</h3><span class="cnt">${followQs.length}</span></div><div class="qgrid" style="margin-top:8px">${followQs.slice(0, 24).map(x => `<article class="qcard t1"><div class="top"><span class="ini">${esc(initials(x.topic))}</span><div style="min-width:0"><h4>${esc(x.t)}</h4><div class="row" style="margin-top:4px">${subjChip(x.s)}<span class="rep">×${x.c} repeats</span><span class="chip ok">✓ Answered</span></div></div></div><div class="tiny muted">${esc(shortName(x.topic))}</div><div class="act"><button class="btn sm pri" data-act="open-q-ans" data-tid="${x.tid}" data-q="${esc(x.t)}" data-cat="${esc(CATN[x.cat] || x.cat)}" data-src="Follow-Up Queue">${ic('book')} Full Answer</button><a class="btn sm" href="#/topic/${x.tid}/ans">Topic Hub</a><button class="btn sm" data-act="pyqdone" data-id="${x.id}">${ic('check')} Mark done</button></div></article>`).join('')}</div></div>`;
    }
    return h;
  }
  let searchIdx = null, searchFilter = 'all';
  function buildSearch() {
    if (searchIdx) return searchIdx; searchIdx = [];
    SUBJ.forEach(s => Object.values(C.subjects[s].topics).forEach(t => {
      if (t.unit === 'Unclassified') return;
      searchIdx.push({ k: 'topic', id: t.id, t: t.name, x: (t.name + ' ' + t.unit).toLowerCase() });
      Object.entries(t.q).forEach(([c, qs]) => qs.forEach(q => searchIdx.push({ k: 'q', id: t.id, c, t: q.t, n: q.c, d: q.d, x: q.t.toLowerCase() })));
      const a = A[t.id];
      if (a) {
        (a.defs || []).forEach(d => searchIdx.push({ k: 'ans', id: t.id, si: 0, sh: 'Definition (' + d.by + ')', snip: d.x, t: t.name, x: (d.by + ' ' + d.x + ' ' + t.name).toLowerCase() }));
        (a.sections || []).forEach((sc, si) => {
          const pts = sc.subs.flatMap(sb => sb.items.map(it => it.t === 'pt' ? it.x : it.t === 'table' ? (it.title + ' ' + it.rows.map(r => r.join(' ')).join(' ')) : it.t === 'flow' || it.t === 'cycle' ? (it.steps || []).join(' → ') : it.t === 'svg' ? (it.cap || it.k) : '')).filter(Boolean);
          const joined = pts.join(' · ');
          searchIdx.push({ k: 'ans', id: t.id, si, sh: sc.h, snip: joined.slice(0, 220), t: t.name, x: (sc.h + ' ' + joined + ' ' + t.name).toLowerCase() });
        });
      }
    }));
    const seenB = new Set();
    Object.entries(C.books || {}).forEach(([u, bs]) => bs.forEach(b => { if (seenB.has(b[2])) return; seenB.add(b[2]); searchIdx.push({ k: 'book', id: b[2], t: b[0] + ' – ' + b[1], u, x: (b[0] + ' ' + b[1] + ' ' + u).toLowerCase() }); }));
    if (window.DIAGRAMS) {
      Object.entries(window.DIAGRAMS).forEach(([dk, dv]) => searchIdx.push({ k: 'dgm', id: dk, t: dv.cap, x: (dk.replace(/_/g, ' ') + ' ' + dv.cap).toLowerCase() }));
    }
    return searchIdx;
  }
  /* ------------------------------------------------------------------ EXAM ANALYSIS & PREDICTED PAPERS (data/analysis.js) */
  const predUI = { key: false };
  const PRI = { vh: 'Very high', h: 'High', m: 'Moderate' };
  const priChip = k => `<span class="pri-chip pri-${k}">${PRI[k]}</span>`;
  function ansBtn(tid, q, label, cat) {
    if (A[tid]) return `<button class="btn sm" data-act="open-q-ans" data-tid="${tid}" data-q="${esc(q)}" data-cat="${esc(cat || 'Predicted question')}" data-src="Exam analysis">${ic('book')} ${label || 'Answer'}</button>`;
    return T(tid) ? `<a class="btn sm" href="#/topic/${tid}/pyq">${ic('file')} Topic & PYQs</a>` : '';
  }
  function vPredict(s, tab) {
    if (!AN) return `<div class="card empty">The exam analysis could not be loaded. Refresh the page.</div>`;
    s = AN.subjects[s] ? s : 'CHN'; tab = ['overview', 'priority', 'paper', 'must'].includes(tab) ? tab : 'overview';
    const X = AN.subjects[s], dl = diffDays(today(), X.date);
    const unis = X.byUni.slice(0, 4).map(([u, n]) => `${u} ${n}`).join(' · ');
    let h = `<div class="s-${s}"><div class="sticky"><div class="seg" role="tablist">${['CHN', 'NR', 'OBG'].map(x => `<button role="tab" aria-selected="${x === s}" data-go="#/predict/${x}/${tab}">${esc(SHORT[x])}</button>`).join('')}</div></div>`;
    h += `<section class="phead"><div class="pt"><div class="eyebrow">Exam analysis · ${fmt(X.date, { weekday: 'short', day: 'numeric', month: 'short' })} · ${esc(X.time)}${dl >= 0 ? ` · ${dl === 0 ? 'today' : 'in ' + dl + ' days'}` : ''}</div><h1>${esc(X.name)}</h1>
      <p>${X.papers} past papers analysed (${X.span[0]}–${X.span[1]}: ${esc(unis)} and more), plus your Sessional I & II and the teachers' revision list. ${esc(X.code)} · ${X.marks} marks · ${esc(X.dur)}.</p>
      <div class="an-legend">${priChip('vh')}${priChip('h')}${priChip('m')}</div></div>${ILL('predict')}</section>`;
    h += `<div class="tabs-in" role="tablist">${[['overview', 'Overview', 'chart'], ['priority', 'Priority', 'target'], ['paper', 'Paper', 'edit'], ['must', 'Must-revise', 'check']].map(([k, l, icn]) => `<button role="tab" aria-selected="${tab === k}" data-go="#/predict/${s}/${k}">${ic(icn)} ${l}</button>`).join('')}</div>`;
    if (tab === 'overview') {
      const us = X.units.filter(u => !/^Unclassified/.test(u[0]) && (u[1] || u[2]));
      const mx = Math.max(...us.map(u => Math.max(u[1], u[2])), 1);
      h += `<div class="card"><h2>Chapter-wise weightage</h2><p class="small muted">Share of all marks asked from each unit. The bar is every university; the dark mark is DRMGR-ERI papers since 2024 (university + sessionals).</p><div class="wbars">${us.map(u => `<div class="wbar"><div class="wl"><b>${esc(u[0])}</b><span>${u[1]}% · DRMGR-ERI ${u[2]}%</span></div><div class="tr"><i style="width:${(u[1] / mx * 100).toFixed(1)}%"></i><u style="left:calc(${(u[2] / mx * 100).toFixed(1)}% - 1.5px)"></u></div></div>`).join('')}</div><div class="wkey"><span><i></i>All universities</span><span><u></u>DRMGR-ERI since 2024</span></div></div>`;
      h += `<div class="card"><h2>Recent trends</h2>${X.trends.map((t, i) => `<div class="trend"><span class="tn">${i + 1}</span><div>${esc(t)}</div></div>`).join('')}</div>`;
      h += `<div class="card"><div class="row between"><h2>Top 5 to start with</h2><a class="small" href="#/predict/${s}/priority">Full list →</a></div>${X.tiers.vh.slice(0, 5).map((x, i) => `<div class="pq vh"><span class="pn">${i + 1}</span><div class="pt">${esc(x.q)}</div><div class="pw"><b>${esc(x.fmt)}.</b> ${esc(x.why)}</div><div class="pa">${ansBtn(x.tid, x.q, 'Answer', 'Very high priority')}</div></div>`).join('')}</div>`;
      h += `<details class="card"><summary style="cursor:pointer;font-weight:650">How these predictions were made</summary><ol class="method small" style="margin:10px 0 0;padding-left:1.2rem">${AN.method.map(m => `<li>${esc(m)}</li>`).join('')}</ol></details>`;
    } else if (tab === 'priority') {
      ['vh', 'h', 'm'].forEach(k => {
        const L = X.tiers[k];
        h += `<div class="sec-title"><h2>${priChip(k)} ${L.length} questions</h2><span class="small muted">${k === 'vh' ? 'Learn these fully – most likely to appear' : k === 'h' ? 'Learn next – good chance' : 'Learn the definitions and lists'}</span></div><div class="card">` +
          L.map((x, i) => `<div class="pq ${k}"><span class="pn">${i + 1}</span><div class="pt">${esc(x.q)}</div><div class="pw"><b>${esc(x.fmt)}.</b> ${esc(x.why)}</div><div class="pa">${ansBtn(x.tid, x.q, 'Answer', PRI[k] + ' priority · ' + x.fmt)}${T(x.tid) ? `<a class="btn sm" href="#/topic/${x.tid}/pyq">${ic('file')} PYQs</a>` : ''}${T(x.tid) ? `<span class="chip">${esc(shortName(T(x.tid).name).slice(0, 38))}</span>` : ''}</div></div>`).join('') + `</div>`;
      });
    } else if (tab === 'paper') {
      let n = 0;
      h += `<div class="row between" style="margin:4px 2px 12px"><label class="switch"><input type="checkbox" id="predKey" ${predUI.key ? 'checked' : ''}> Show answer key & reasons</label><span class="small muted">Write it in 3 hours, then check.</span></div>`;
      h += `<article class="paper"><header class="paper-head"><div class="uni">Dr. M.G.R. Educational and Research Institute · Faculty of Nursing</div><h2>${esc(X.name)}</h2><div class="small">Predicted university paper · B.Sc. Nursing VII Semester</div><div class="meta"><span>${esc(X.code)}</span><span>${esc(X.dur)}</span><span>Max. ${X.marks} marks</span><span>${fmt(X.date, { day: 'numeric', month: 'long', year: 'numeric' })}</span></div></header>`;
      X.paper.forEach(sec => {
        h += `<section class="psec"><div class="psec-h"><h3>${esc(sec.t)}</h3><span class="mk">${esc(sec.m)}</span></div>`;
        sec.items.forEach((it, i) => {
          const opts = it.opts ? `<div class="opts">${it.opts.map((o, j) => `<span class="${predUI.key && j === it.ans ? 'ans' : ''}">${'abcd'[j]}) ${esc(o)}${predUI.key && j === it.ans ? ' ✓' : ''}</span>`).join('')}</div>` : '';
          h += `<div class="pitem"><span class="no">${i + 1}.</span><div><div class="tx">${esc(it.q)}</div>${opts}${predUI.key && it.why ? `<div class="why">${ic('bulb')} ${esc(it.why)}</div>` : ''}${it.opts ? '' : `<div class="pa">${ansBtn(it.tid, it.q, 'Model answer', sec.t.replace(/^.*?·\s*/, ''))}</div>`}</div></div>`;
        });
        if (sec.backup) h += `<details class="tq-more" style="margin-top:6px"><summary>${ic('repeat')} If these essays don't come – next most likely</summary>${sec.backup.map(b => `<div class="qitem">${esc(b.q)} <span class="pa" style="display:inline-flex;margin-left:6px">${ansBtn(b.tid, b.q, 'Answer', 'Backup essay')}</span></div>`).join('')}</details>`;
        h += `</section>`;
      });
      h += `</article>`;
    } else {
      h += `<div class="card"><h2>Must-revise – ${esc(SHORT[s])}</h2><p class="small muted">In this order. Tick a topic in the app when you can write it without looking.</p>${X.must.map(([tid, f], i) => `<div class="must"><span class="mi">${i + 1}</span><div class="mt">${T(tid) ? `<a href="#/topic/${tid}">${esc(shortName(T(tid).name))}</a>` : esc(tid)}${learned(tid) ? ' <span class="chip ok">learned</span>' : ''}<div>${esc(f)}</div></div></div>`).join('')}</div>`;
      h += `<div class="card"><h2>Final list – all three papers</h2><p class="small muted">The 20 topics most worth your time, highest first.</p>${AN.final.filter(T).map((tid, i) => { const sj = subjOf(tid); return `<div class="must s-${sj}"><span class="mi">${i + 1}</span><div class="mt">${subjChip(sj)} <a href="#/topic/${tid}">${esc(shortName(T(tid).name))}</a>${learned(tid) ? ' <span class="chip ok">learned</span>' : ''}</div></div>`; }).join('')}</div>`;
    }
    return h + `</div>`;
  }
  function vSearch(q) {
    const fts = [['all', 'All'], ['topic', 'Topics'], ['ans', 'Answer content'], ['q', 'PYQs'], ['book', 'Textbooks'], ['dgm', 'Diagrams']];
    return `<div class="card"><h1>Search everything</h1><div class="searchbox" style="margin-top:8px">${ic('search')}<input type="search" id="gsearch" placeholder="e.g. partograph, Pritchard, chi-square, ASHA, PPH, fetal skull" value="${esc(q || '')}" aria-label="Search everything"></div>
      <div class="seg" style="margin-top:8px">${fts.map(([k, l]) => `<button aria-selected="${searchFilter === k}" data-act="sfilt" data-v="${k}">${l}</button>`).join('')}</div></div><div id="searchResults">${searchResults(q || '')}</div>`;
  }
  function searchResults(q) {
    q = q.trim().toLowerCase(); if (q.length < 2) return `<p class="small muted">Instant search across ${Object.keys(A).length} full answers, ${SUBJ.reduce((a, s) => a + C.subjects[s].nq, 0)} PYQs, ${window.DIAGRAMS ? Object.keys(window.DIAGRAMS).length : 0} labelled diagrams, and all linked Drive textbooks.</p>`;
    const terms = q.split(/\s+/), hits = buildSearch().filter(e => terms.every(w => e.x.includes(w)));
    const show = k => searchFilter === 'all' || searchFilter === k;
    const tp = show('topic') ? hits.filter(e => e.k === 'topic') : [];
    const an = show('ans') ? hits.filter(e => e.k === 'ans').slice(0, 40) : [];
    const dg = show('dgm') ? hits.filter(e => e.k === 'dgm') : [];
    const bk = show('book') ? hits.filter(e => e.k === 'book') : [];
    const qs = show('q') ? hits.filter(e => e.k === 'q').sort((a, b) => b.n - a.n).slice(0, 120) : [];
    let h = '';
    if (tp.length) { const seen = new Set(); h += `<div class="card"><h3>Topics <span class="cnt">${tp.length}</span></h3>${tp.filter(e => !seen.has(e.id) && seen.add(e.id)).map(e => tcard(e.id, false)).join('')}</div>`; }
    if (dg.length) h += `<div class="card"><h3>${ic('map')} Labelled diagrams <span class="cnt">${dg.length}</span></h3>${dg.map(e => `<figure class="dgm"><div style="max-width:560px;margin:0 auto">${window.DIAGRAMS[e.id].svg}</div><figcaption class="cap">${esc(e.t)}</figcaption></figure>`).join('')}</div>`;
    if (an.length) h += `<div class="card"><h3>${ic('book')} Matching answer sections <span class="cnt">${an.length}</span></h3>${an.map(e => `<div class="qitem"><a href="#/topic/${e.id}/ans/${e.si}" style="font-weight:800">${esc(SHORT[subjOf(e.id)])} › ${esc(shortName(e.t))} · §${e.si + 1} ${esc(e.sh)} →</a><div class="small muted" style="margin-top:3px">${esc(e.snip)}${e.snip.length >= 218 ? '…' : ''}</div></div>`).join('')}</div>`;
    if (bk.length) h += `<div class="card"><h3>${ic('book')} Textbook chapters <span class="cnt">${bk.length}</span></h3>${bk.map(e => `<div class="bookln"><div class="bk-meta"><b>${esc(e.t)}</b><span>${esc(e.u)}</span></div><div class="bk-acts"><button class="btn sm pri" data-act="preview" data-id="${esc(e.id)}" data-title="${esc(e.t)}">${ic('eye')} Preview</button><a class="btn sm" href="https://drive.google.com/file/d/${esc(e.id)}/view" target="_blank" rel="noopener noreferrer">${ic('ext')} Drive</a></div></div>`).join('')}</div>`;
    if (qs.length || searchFilter === 'q') h += `<div class="card"><h3>PYQ Questions <span class="cnt">${qs.length}</span></h3>${qs.map(e => `<div class="qitem ${e.d ? 'dr' : ''}">${esc(e.t)}${e.n > 1 ? `<span class="rep">×${e.n}</span>` : ''}<div class="meta">${CATN[e.c]} · <a href="#/topic/${e.id}">${esc(SHORT[subjOf(e.id)])} › ${esc(shortName(T(e.id).name))}</a></div></div>`).join('') || '<p class="small muted">No questions found.</p>'}</div>`;
    return h || `<div class="card empty">No matches found for “${esc(q)}”. Try a shorter keyword.</div>`;
  }
  function vMethods() {
    const M = [
      ['Active recall', 'brain', 'Close the book and pull the answer out of memory (blurting, flashcards, quizzes). Retrieval strengthens memory far more than re-reading.', 'Every level has a Blurt step, flashcards and a quiz.'],
      ['Spaced repetition 1-3-7', 'repeat', 'Revise each topic 1, 3 and 7 days after learning it, just before you forget.', 'The "Revision due" list does this for you.'],
      ['Heading-first method', 'list', 'Memorise the heading ladder of every answer. In the exam, write the headings first – points come back once the skeleton is on paper.', 'See Memorise → Heading ladder in every topic.'],
      ['Spider diagrams', 'map', 'Turn each answer into a radial map: centre topic, coloured branches for headings, leaves for sub-points. Redraw it from memory.', 'Every topic has a Mind map tab.'],
      ['Mnemonics & chunking', 'bulb', 'Group lists into 3–7 chunks and give them a memorable word (e.g. HHSOA for causes of maternal death).', 'Each topic has a memory trick.'],
      ['Feynman technique', 'edit', 'Explain the topic aloud in simple words as if teaching a junior. Wherever you get stuck is what you need to re-read.', 'Use it during night recall.'],
      ['Interleaving', 'cards', 'Mix subjects within a day (OBG → CHN → NR) instead of one subject all day; it improves long-term memory and exam flexibility.', 'Your daily blocks are already interleaved.'],
      ['Timed answer writing', 'clock', 'Practise writing to time: 25–30 min per 15-mark essay, 8 min per short note. Speed comes only from writing.', 'Phase 2 and the mocks train this.'],
      ['50/10 focus cycles', 'target', '50 minutes of deep focus, 10-minute break, phone in another room. Three cycles make one block.', ''],
      ['Sleep & health', 'moon', 'Sleep 7–8 hours – memory consolidates during sleep. Water, short walks and regular meals keep your brain sharp.', 'Phase 3 last day is a light day on purpose.']
    ];
    return `<div class="card"><h1>${ic('brain')} Study methods that work</h1><p class="small muted" style="margin-bottom:0">Evidence-based techniques built into this app. Use all of them together.</p></div><div class="grid g2">${M.map(m => `<div class="card"><div class="row"><span class="ti v" style="width:40px;height:40px;border-radius:13px;display:grid;place-items:center;color:#fff;background:var(--grad)">${ic(m[1])}</span><h3>${m[0]}</h3></div><p class="small">${m[2]}</p>${m[3] ? `<p class="tiny" style="color:var(--brand);font-weight:700;margin-bottom:0">${m[3]}</p>` : ''}</div>`).join('')}</div>
      <div class="card"><h2>Exam answer format (essays)</h2><ol class="ladder"><li><div><b>Definition</b><small>"According to WHO/INC/author…" – underline key words</small></div></li><li><div><b>Introduction</b><small>2–3 lines on significance</small></div></li><li><div><b>Classification / types</b><small>table or tree diagram</small></div></li><li><div><b>Main body under headings</b><small>points, flow charts, labelled diagram</small></div></li><li><div><b>Nursing role / management</b><small>assessment → diagnosis → interventions → education</small></div></li><li><div><b>Conclusion</b><small>2 lines</small></div></li></ol></div>`;
  }
  const IN_APP = /VIISemPrepApp/.test(navigator.userAgent);
  const APK = 'https://github.com/notmymeritbutbygracedevolpers/notmymeritbutbygracedevolpers.github.io/releases/download/android-latest/vii-sem-prep.apk';
  const appCard = () => IN_APP ? '' : `<div class="card soft"><h2>${ic('download')} Android app</h2><p class="small">Install VII Sem Prep on your Android phone: it opens this study app full screen with its own icon, keeps your progress and works offline. New content arrives automatically, so you never need to reinstall for updates.</p><a class="btn pri" style="white-space:normal" href="${APK}" rel="noopener">${ic('download')} Download Android app (APK)</a><p class="tiny muted" style="margin-bottom:0">After downloading, open the file and allow “Install unknown apps” for your browser when Android asks. iPhone: open this site in Safari → Share → Add to Home Screen.</p></div>`;
  function vSettings() {
    return appCard() + planCard() + `<div class="card"><h1>${ic('gear')} Settings</h1><div class="row" style="margin-top:10px"><span class="small" style="width:7rem;font-weight:700">Theme</span><div class="seg">${['auto', 'light', 'dark'].map(x => `<button aria-selected="${S.theme === x}" data-act="settheme" data-v="${x}">${x[0].toUpperCase() + x.slice(1)}</button>`).join('')}</div></div>
      <div class="row" style="margin-top:10px"><label class="small" style="width:7rem;font-weight:700" for="exd">Exam date</label><input type="date" id="exd" style="width:auto" value="${esc(examDate())}"></div></div>
      <div class="card"><h2>Backup & move devices</h2><p class="small muted">Progress is saved on this device. Export it and import on your phone or laptop to continue there.</p><div class="row"><button class="btn" data-act="export">${ic('download')} Export progress</button><label class="btn">${ic('upload')} Import<input type="file" accept="application/json" id="imp" hidden></label><button class="btn" data-act="reset">${ic('reset')} Reset progress</button></div></div>
      <div class="card"><h2>About</h2><p class="small">Built from ${AR.length} previous papers (DRMGR-ERI, TNMGRMU, KUHS, RGUHS, MUHS · 2009–2026). Questions are sorted into the INC 2021 syllabus. Answers are written point-wise from the standard textbooks (CBS, Park, Dutta, Suresh K Sharma) and official guidelines; check programme figures against the latest government data. Content updates arrive automatically when you're online; everything works offline after the first visit.</p>${IN_APP ? '<p class="tiny muted">You are using the Android app.</p>' : ''}<a class="btn sm" href="${esc(C.vault)}" target="_blank" rel="noopener noreferrer">Open Drive vault ↗</a></div>`;
  }

  /* ------------------------------------------------------------------ ROUTER */
  let lastRoute = '';
  function route() {
    if (tick) { clearInterval(tick); tick = null; }
    const raw = location.hash.replace(/^#\/?/, '') || 'home';
    const [path, qs] = raw.split('?'); const p = path.split('/'); const params = new URLSearchParams(qs || '');
    let html, tab = 'home';
    switch (p[0]) {
      case 'home': html = vHome(); break;
      case 'level': html = vLevel(p[1]); break;
      case 'quiz': html = vQuiz(p[1]); break;
      case 'flash': html = vFlash(decodeURIComponent(p[1] || '')); break;
      case 'topic': html = vTopic(p[1], p[2]); tab = 'syllabus'; break;
      case 'syllabus': html = vSyllabus(p[1]); tab = 'syllabus'; break;
      case 'pyq': html = vPyq(p[1], p[2]); tab = 'pyq'; break;
      case 'sprint': html = vSprint(); tab = 'sprint'; break;
      case 'mocks': html = vMocks(); tab = 'sprint'; break;
      case 'mock': html = vMock(p[1], p[2]); tab = 'sprint'; break;
      case 'archive': html = vArchive(p[1], p[2]); tab = 'pyq'; break;
      case 'predict': html = vPredict(p[1], p[2]); tab = 'predict'; break;
      case 'revise': html = vRevise(); break;
      case 'model': html = vModel(p[1]); tab = 'sprint'; break;
      case 'search': html = vSearch(params.get('q')); break;
      case 'methods': html = vMethods(); break;
      case 'settings': html = vSettings(); break;
      default: html = vHome();
    }
    main.innerHTML = html;
    renderChrome(tab);
    if (p[0] === 'mock' && S.timers[`${p[1]}-${p[2]}`] && S.timers[`${p[1]}-${p[2]}`].run) startTick(`${p[1]}-${p[2]}`);
    const yc = document.querySelector('.ychip[aria-selected=true]'); if (yc && raw !== lastRoute) yc.scrollIntoView({ inline: 'center', block: 'nearest' });
    document.querySelectorAll('.seg [aria-selected=true]').forEach(b => { if (raw !== lastRoute) b.scrollIntoView({ inline: 'center', block: 'nearest' }); });
    lastRoute = raw;
  }
  function rerender() { const y = window.scrollY; const segs = [...document.querySelectorAll('.seg,.years')].map(e => e.scrollLeft); route(); document.querySelectorAll('.seg,.years').forEach((e, i) => { if (segs[i] != null) e.scrollLeft = segs[i]; }); window.scrollTo(0, y); }
  function startTick(id) {
    tick = setInterval(() => { const el = document.getElementById('timer'); if (!el) return; const left = timerLeft(id); el.textContent = fmtTime(left); if (left <= 0) { const t = S.timers[id]; t.used = 3 * 3600 * 1000; t.run = 0; save(); clearInterval(tick); toast('Time is up – stop writing!'); rerender(); } }, 1000);
  }
  function applyTheme() { const t = S.theme, dark = t === 'dark' || (t === 'auto' && window.matchMedia && matchMedia('(prefers-color-scheme: dark)').matches); document.documentElement.dataset.theme = dark ? 'dark' : 'light'; }

  /* ------------------------------------------------------------------ EVENTS (single delegated handlers) */
  document.addEventListener('click', e => {
    const go = e.target.closest('[data-go]');
    if (go) { e.preventDefault(); const h = go.dataset.go; if (location.hash === h) rerender(); else location.hash = h; return; }
    if (e.target.classList && e.target.classList.contains('modal')) { e.target.remove(); return; }
    const b = e.target.closest('[data-act]'); if (!b) return;
    const a = b.dataset.act, id = b.dataset.id;
    switch (a) {
      case 'open-q-ans': openQuestionAnswer(b.dataset.tid, b.dataset.q, b.dataset.cat, b.dataset.src); return;
      case 'pyqshowall': pyqUI.showAll = true; break;
      case 'plan-mode': planCfg().mode = b.dataset.mode === 'full' ? 'full' : 'model'; save(); rebuildPlan(); toast(b.dataset.mode === 'full' ? 'Switched to Option 2 · original full plan' : 'Switched to Option 1 · model exam first'); break;
      case 'copy-prompt': {
        const txt = b.dataset.text || '';
        if (navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(txt).then(() => toast('Prompt copied ✓')).catch(() => {
            const ta = document.createElement('textarea'); ta.value = txt; document.body.appendChild(ta); ta.select(); document.execCommand('copy'); ta.remove(); toast('Prompt copied ✓');
          });
        } else {
          const ta = document.createElement('textarea'); ta.value = txt; document.body.appendChild(ta); ta.select(); document.execCommand('copy'); ta.remove(); toast('Prompt copied ✓');
        }
        return;
      }
      case 'theme': S.theme = document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark'; save(); applyTheme(); break;
      case 'settheme': S.theme = b.dataset.v; save(); applyTheme(); break;
      case 'learn': setLearned(id, !learned(id)); { const d = C.plan[levelIdx(location.hash.split('/')[2])]; if (d) setTimeout(() => checkLevelComplete(d), 50); } break;
      case 'unlearn': setLearned(id, false); break;
      case 'rev': revise(id); { const n = nextDue(id); toast(n ? 'Revised ✓ – next on ' + fmt(n) : 'Revision cycle complete ✓'); } break;
      case 'flip': flashState.flip = !flashState.flip; break;
      case 'flashans': { const deck = deckFor(flashState.key), c = deck[flashState.i]; if (c) { S.flash[c.k] = Number(b.dataset.v); if (b.dataset.v === '1') award('FC:' + c.k, 2, true); save(); } flashState.i++; flashState.flip = false; } break;
      case 'flashrestart': flashState.i = 0; flashState.flip = false; break;
      case 'mcq': {
        const key = b.dataset.q, i = Number(b.dataset.i), j = Number(b.dataset.j);
        const q = S.quiz[key] = S.quiz[key] || {}; if (q[i] != null) return; q[i] = j; save();
        const list = key.startsWith('L') ? (() => { const d = C.plan[levelIdx(key.slice(1))]; let l = levelMCQs(dayTopics(d)); if (d.kind !== 'study') l = l.slice(0, 15); return l; })() : key.startsWith('T') ? A[key.slice(1)].mcq : null;
        const m = list ? list[i] : null;
        if (m && m.a === j) award('Q:' + key + ':' + i, 5, true);
        if (key.startsWith('M')) { /* mock MCQ: no xp */ }
        toast(m ? (m.a === j ? 'Correct! ✓' : 'Not quite – see the right answer') : 'Answer saved');
        if (key.startsWith('L')) { const d = C.plan[levelIdx(key.slice(1))]; if (d) setTimeout(() => checkLevelComplete(d), 50); }
      } break;
      case 'quizreset': delete S.quiz[b.dataset.q]; save(); break;
      case 'tier': pyqUI.tier = b.dataset.v; break;
      case 'pyqdone': if (S.pyq[id]) { delete S.pyq[id]; unaward('P:' + id); } else { S.pyq[id] = 1; award('P:' + id, 3, true); } save(); break;
      case 'tstart': { const t = S.timers[id] = S.timers[id] || {}; if (t.run) { t.used = (t.used || 0) + Date.now() - t.run; t.run = 0; } else t.run = Date.now(); save(); } break;
      case 'treset': confirmModal('Reset the timer to 3:00:00?', () => { delete S.timers[id]; save(); toast('Timer reset'); }); return;
      case 'mockdone': { const m = S.mocks[id] = S.mocks[id] || {}; m.done = !m.done; const sc = document.getElementById('score'); if (sc) m.score = sc.value; if (m.done) award('M:' + id, 40); else unaward('M:' + id); save(); const d = C.plan.find(p => p.mock === id); if (d) setTimeout(() => checkLevelComplete(d), 50); } break;
      case 'export': { const blob = new Blob([JSON.stringify(S, null, 1)], { type: 'application/json' }); const u = URL.createObjectURL(blob), l = document.createElement('a'); l.href = u; l.download = `vii-sem-prep-progress-${today()}.json`; document.body.appendChild(l); l.click(); l.remove(); setTimeout(() => URL.revokeObjectURL(u), 1000); } return;
      case 'reset': confirmModal('Delete ALL progress on this device? Export a backup first if you might need it.', () => { S = blank(); S.migrated = 1; rebuildPlan(); save(); applyTheme(); toast('Progress reset'); }); return;
      case 'preview': openDrivePreview(id, b.dataset.title || ''); return;
      case 'docpreview': openDocPreview(id, b.dataset.title || ''); return;
      case 'fullmap': openFullMindmap(id); return;
      case 'sfilt': searchFilter = b.dataset.v; break;
      case 'closemodal': b.closest('.modal').remove(); return;
      default: return;
    }
    rerender();
  });
  document.addEventListener('keydown', e => { if ((e.key === 'Enter' || e.key === ' ') && e.target.matches('[data-act=flip]')) { e.preventDefault(); flashState.flip = !flashState.flip; rerender(); } if (e.key === 'Escape') { const m = document.querySelector('.modal'); if (m) m.remove(); } });
  document.addEventListener('change', e => {
    const el = e.target;
    if (el.dataset.key) {
      if (el.checked) { S.checks[el.dataset.key] = 1; if (el.dataset.xp) award('C:' + el.dataset.key, Number(el.dataset.xp), true); } else { delete S.checks[el.dataset.key]; unaward('C:' + el.dataset.key); }
      save(); const date = el.dataset.key.startsWith('tq:') ? (location.hash.match(/level\/(\d{4}-\d\d-\d\d)/) || [])[1] : el.dataset.key.split(':')[1]; const d = date && C.plan[levelIdx(date)]; rerender(); if (d) checkLevelComplete(d); return;
    }
    if (el.dataset.mockscore) { const m = S.mocks[el.dataset.mockscore] = S.mocks[el.dataset.mockscore] || {}; m.score = el.value; save(); toast('Score saved'); return; }
    if (el.id === 'pyqHide') { pyqUI.hide = el.checked; rerender(); return; }
    if (el.id === 'predKey') { predUI.key = el.checked; rerender(); return; }
    if (el.id === 'plan-start') { let v = el.value; if (!/^\d{4}-\d\d-\d\d$/.test(v)) return; if (v < PLAN_MIN) v = PLAN_MIN; if (v > PLAN_MAX) v = PLAN_MAX; planCfg().start = v; save(); rebuildPlan(); toast('Plan re-made from ' + fmt(v)); rerender(); return; }
    if (el.id === 'exd') { S.exam = el.value; save(); toast('Exam date saved'); return; }
    if (el.id === 'imp' && el.files[0]) {
      const r = new FileReader();
      r.onload = () => { try { const o = JSON.parse(r.result); if (typeof o !== 'object' || !o.topics) throw 0; S = Object.assign(blank(), o); S.migrated = 1; rebuildPlan(); save(); applyTheme(); toast('Progress imported'); rerender(); } catch (x) { toast('That file is not a progress backup'); } };
      r.readAsText(el.files[0]);
    }
  });
  let inT;
  document.addEventListener('input', e => {
    const el = e.target;
    if (el.dataset.note) { clearTimeout(inT); inT = setTimeout(() => { S.notes[el.dataset.note] = el.value; save(); }, 400); }
    if (el.id === 'pyqSearch') { pyqUI.q = el.value; const p = location.hash.split('/'); const s = C.subjects[p[2]] ? p[2] : 'OBG', c = p[3] || 'ESSAY'; document.getElementById('pyqResults').innerHTML = pyqResults(pyqItems()[s][CATS.some(x => x[0] === c) ? c : 'ESSAY'], c); }
    if (el.id === 'gsearch') { clearTimeout(inT); inT = setTimeout(() => { history.replaceState(null, '', '#/search?q=' + encodeURIComponent(el.value)); document.getElementById('searchResults').innerHTML = searchResults(el.value); }, 250); }
  });
  if (window.matchMedia) { const mq = matchMedia('(prefers-color-scheme: dark)'); if (mq.addEventListener) mq.addEventListener('change', applyTheme); }
  function jumpSec() { const p = location.hash.replace(/^#\/?/, '').split('/'); if (p[0] !== 'topic' || p[3] == null) return false; const el = document.getElementById('sec-' + p[3]); if (!el) return false; const y = el.getBoundingClientRect().top + window.scrollY - 76; window.scrollTo({ top: y, behavior: 'instant' }); el.classList.add('flash'); return true; }
  window.addEventListener('hashchange', () => { route(); if (!jumpSec()) window.scrollTo({ top: 0, behavior: 'instant' }); main.focus({ preventScroll: true }); });
  window.__closeActiveModal = function() { const m = document.querySelector('.modal'); if (m) { m.remove(); return true; } return false; };
  applyTheme(); route(); setTimeout(jumpSec, 50);
  if ('serviceWorker' in navigator && /^https?:$/.test(location.protocol)) navigator.serviceWorker.register('sw.js').catch(() => { });
})();
