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
  (function noSec(o, d) { if (d > 12) return; for (const k in o) { const v = o[k]; if (typeof v === 'string') { if (v.indexOf('§') >= 0) o[k] = v.replace(/§\s?\d+(\.\d+)*\s*/g, '').replace(/\(\s*\)/g, ''); } else if (v && typeof v === 'object') noSec(v, d + 1); } })(A, 0);
  const ILL = n => (window.ILLUS ? `<div class="ill-wrap" aria-hidden="false">${window.ILLUS.svg(n)}</div>` : '');
  // memory tricks may be stored as {title,x} or as plain text – normalise both
  Object.values(A).forEach(x => { if (x && typeof x.mnemonic === 'string') x.mnemonic = { title: 'Memory trick', x: x.mnemonic }; });
  let KEY = 'vii-prep-v2';
  const main = document.getElementById('main');
  let tick = null;

  /* ------------------------------------------------------------------ icons */
  const I = {
    chevd: '<path d="m6 9 6 6 6-6"/>',
    info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>',
    grid: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
    arrowr: '<path d="M5 12h14M13 6l6 6-6 6"/>',
    dot: '<circle cx="12" cy="12" r="3"/>',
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
  /* ---------- student profiles (v7.5): each student's progress is kept under its own key */
  const PROF_KEY = 'vii-profiles';
  const PROF = (() => { try { return JSON.parse(sget(PROF_KEY) || 'null'); } catch (e) { return null; } })() || { cur: '', list: [] };
  const curProf = () => PROF.list.find(p => p.id === PROF.cur) || null;
  const saveProf = () => sset(PROF_KEY, JSON.stringify(PROF));
  (() => { const p = curProf(); if (p && !p.legacy) KEY = 'vii-prep-v2:' + p.id; })();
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
  const save = () => { S._u = Date.now(); sset(KEY, JSON.stringify(S)); pushWidget(); if (typeof queueSync === 'function') queueSync(); };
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
    return `<span class="seclink">${q.x.map(i => `<a href="#/topic/${id}/ans/${i}">→ ${esc(shortName(a.sections[i].h).slice(0, 38))}</a>`).join(' ')}</span>`;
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
      a.sections.map((sc, i) => chk(`s:${id}:${i}`, `<a href="#/topic/${id}/ans/${i}">${i + 1}. ${esc(sc.h)}</a> ${askedBadge(id, i)}`)).join('') +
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
        qs.map(q => `<div class="qitem ${q.d ? 'dr' : ''}">${esc(q.t)}${q.c > 1 ? `<span class="rep">×${q.c}</span>` : ''}<div class="meta">${srcLinks(id, q.s, 3)} ${secLink(id, q)} ${A[id] ? `<button class="btn sm pri" style="margin-left:6px;padding:2px 8px;font-size:.72rem" data-act="open-q-ans" data-tid="${id}" data-q="${esc(q.t)}" data-cat="${esc(CATN[c] || c)}" data-src="Daily Study Level">Full Answer</button>` : ''}</div></div>`).join(''); });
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
  const TABS = [['home', 'Home', 'home'], ['syllabus', 'Study', 'book'], ['practice', 'Practice', 'quiz'], ['pyq', 'PYQs', 'file'], ['sprint', 'Plan', 'bolt']];
  function renderChrome(tab) {
    const dark = document.documentElement.dataset.theme === 'dark';
    document.getElementById('topActions').innerHTML =
      `${S.ft && S.ft.end ? `<a class="pill ft-pill" href="#/focus" title="Focus timer running">⏱ <b data-ft>--:--</b></a>` : ''}<span class="pill" title="Study streak">🔥 ${streak()}</span><span class="pill xp hide-xs" title="Total XP">${ic('star')} ${xpTotal()} XP</span>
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
    const secs = Object.entries(x.sec || {}).flatMap(([tid, is]) => A[tid] ? is.filter(i => A[tid].sections[i]).map(i => `<a href="#/topic/${tid}/ans/${i}">→ ${esc(shortName(A[tid].sections[i].h).slice(0, 42))}</a>`) : []).join(' ');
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
  function levelPath() {
    const li = currentLevel(); let h = '';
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
      const pyqBody = tids.map(id => `<details class="card flat soft" style="margin:8px 0"><summary style="cursor:pointer;font-weight:800">${subjChip(subjOf(id))} ${esc(shortName(T(id).name))} <span class="small muted">· asked ${T(id).n}×</span></summary>${patternTable(id)}${studyPlanFor(id)}<div class="small" style="margin-top:10px"><b>Past questions</b> (tap a link to jump to that part of the answer):</div>${todaysPyqs(id)}<a class="small" href="#/topic/${id}/pyq">All PYQs of this topic →</a></details>`).join('');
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
    if (key === 'vh') return levelCards(Object.keys(TIER).filter(id => TIER[id] === 'vh' && A[id]));
    const d = C.plan[levelIdx(key)]; return d ? levelCards(dayTopics(d)) : [];
  }
  function vFlash(key) {
    const deck = deckFor(key);
    if (flashState.key !== key) flashState = { key, i: 0, flip: false };
    if (!deck.length) return key === 'due' ? `<div class="card empty">${ic('cards')}<p><b>Nothing due for revision yet.</b><br>Cards appear here 1, 3 and 7 days after you mark a topic learned.</p><a class="btn pri" href="#/flash/vh">${ic('play')} Practise very-high-priority cards</a></div>` : `<div class="card empty">No flashcards yet for these topics.</div>`;
    const back = key.startsWith('t:') ? `#/topic/${key.slice(2)}/mem` : key === 'due' || key === 'vh' ? '#/revise' : `#/level/${key}`;
    if (flashState.i >= deck.length) {
      const flagKey = key.startsWith('t:') || key === 'due' || key === 'vh' ? null : 'f:' + key;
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
    return `<div class="st-links">${r.sec.filter(i => a.sections[i]).map(i => `<a href="#/topic/${r.tid}/ans/${i}" onclick="var m=this.closest('.modal');if(m)m.remove()">→ ${esc(other)}${esc(a.sections[i].h.slice(0, 48))}</a>`).join('')}</div>`;
  }
  function answerHtml(id, qContext) {
    const a = A[id];
    if (!a) return '<div class="notice">Structured answer not found for this topic.</div>';
    let h = '';
    if (qContext && qContext.q) {
      h += `<div class="q-exact-banner"><div class="row between" style="margin-bottom:4px"><span class="chip pri">${esc(qContext.cat || 'University Exam Question')}</span>${qContext.src ? `<span class="tiny muted">${esc(qContext.src)}</span>` : ''}</div><div class="q-exact-text"><b>Question:</b> ${esc(qContext.q)}</div></div>`;
    }
    const refb = a.ref ? `<div class="refbar">${ic('book')} <span><b>Standard References:</b> ${esc(a.ref)}</span></div>` : '';
    h += '\u0001REF\u0001';
    if (a.sections && a.sections.length > 1) {
      h += `<div class="synopsis-box"><div class="syn-hd">${ic('list')} <b>Synopsis / Outline Classification</b> <span class="tiny muted">(${a.sections.length} exam sections — tap to jump)</span></div><ol class="syn-list">${a.sections.map((s, i) => `<li><a href="javascript:void(0)" onclick="document.getElementById('sec-${i}')?.scrollIntoView({behavior:'smooth',block:'start'})">${esc(s.h)}</a></li>`).join('')}</ol></div>`;
    }
    if (a.tip) h += `<div class="tip">${ic('bulb')}<div><b>Examiner's tip:</b> ${esc(a.tip)}</div></div>`;
    h += introHtml(id);
    a.defs.forEach(d => { const gen = /general/i.test(d.by); h += `<div class="defn"><span class="by">${gen ? 'General definition:' : 'According to ' + esc(d.by) + ','}</span> ${esc(d.x)}</div>`; });
    a.sections.forEach((s, i) => {
      h += `<div class="ans-sec" id="sec-${i}"><div class="h"><span class="n">${i + 1}</span><h3>${esc(s.h)}</h3></div>${askedBadge(id, i) ? `<div class="askrow">${askedBadge(id, i)}</div>` : ''}<div class="ans-body">`;
      let subIdx = 0;
      s.subs.forEach(b => { if (b.h) { subIdx++; h += `<div class="subh"><span class="subn">${i + 1}.${subIdx}</span> ${esc(b.h)}</div>`; } h += itemsHtml(b.items); });
      h += `</div></div>`;
    });
    h += xtraHtml(id) + conclHtml(id);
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
    return termify(h, 80).replace('\u0001REF\u0001', refb);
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
    return `<details class="q-ans-prev"><summary>${ic('eye')} Preview Study Answer${sec ? ' – ' + esc(sec.h) : ''}</summary><div class="q-ans-body">${def}${ptsHtml}${frame}<div style="margin-top:6px"><a class="btn sm pri" href="#/topic/${id}/ans/${si}">Open Full Answer →</a></div></div></details>`;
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
    if (a && tab === 'ans') h += fullMarkCard(id) + `<div class="card">${answerHtml(id)}</div>${a.write ? `<div class="card soft"><h3>${ic('edit')} How to write it in the exam</h3><p class="small">${esc(a.write)}</p></div>` : ''}`;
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
        return `<div class="card"><div class="row between"><h3>${esc(l)}</h3><span class="cnt">${qs.length}</span></div>${qs.map(q => `<div class="qitem ${q.d ? 'dr' : ''}">${esc(q.t)}${q.c > 1 ? `<span class="rep">×${q.c}</span>` : ''}<div class="meta">${srcLinks(id, q.s, 8)}${q.m ? ` +${q.m}` : ''} ${secLink(id, q)}</div>${pyqQuickPreview(id, q)}</div>`).join('')}</div>`;
      }).join('');
      if (!any) h += `<div class="card empty">Not asked in the collected papers yet – it is in the syllabus, so study it once.</div>`;
      h += `<p class="tiny muted">Yellow = asked in DRMGR-ERI papers. ×N = number of papers that asked it. → links open the part of the answer that covers it.</p>`;
    }
    if (tab === 'ans' || tab === 'pyq') h += answerDocsCard(id) + booksCard(id);
    h += `<div class="card"><h3>${ic('edit')} My notes</h3><textarea data-note="${id}" placeholder="Page numbers, extra points, your own mnemonics…" aria-label="My notes">${esc(S.notes[id] || '')}</textarea><div class="tiny muted">Saved automatically on this device.</div></div></div>`;
    return h;
  }

  /* ================================================================== v6 · COACH · FOCUS TIMER · REMINDERS · MCQ BANK · MODEL PAPERS · INC SYLLABUS · GLOSSARY */
  const MB = (window.MCQBANK && window.MCQBANK.items) || [];
  const FMK = window.FULLMARKS || { fm: {}, xtra: {}, gloss: [] };
  const SYL = window.SYLLABUS || null;
  const MPAP = window.MODELPAPERS || [];
  const X = (k, d) => (S[k] == null ? (S[k] = d) : S[k]);
  const hm = m => { m = Math.max(0, Math.round(m)); const h = Math.floor(m / 60), r = m % 60; return h ? `${h} h${r ? ' ' + r + ' m' : ''}` : `${r} m`; };
  const pad2 = n => String(n).padStart(2, '0');
  const at = (d, t) => new Date(d + 'T' + (t || '00:00') + ':00');

  /* ---------- exams & countdown */
  function examList() {
    const out = [];
    (M.exams || []).forEach(e => out.push({ kind: 'model', s: e.subj, date: e.date, t: '13:00', end: '15:00', short: e.short || e.subj, label: (e.short || e.subj) + ' model exam' }));
    (Array.isArray(C.exams) ? C.exams : []).forEach(e => out.push({ kind: 'uni', s: e.subj, date: e.date, t: '10:00', end: '13:00', short: e.short || e.subj, label: (e.short || e.subj) + ' university exam' }));
    return out.sort((a, b) => (a.date + a.t < b.date + b.t ? -1 : 1));
  }
  const nextExam = () => { const n = Date.now(); return examList().find(e => at(e.date, e.end) > n); };
  function cd(e) { const ms = Math.max(0, at(e.date, e.t) - Date.now()); return { ms, d: Math.floor(ms / 864e5), h: Math.floor(ms % 864e5 / 36e5), m: Math.floor(ms % 36e5 / 6e4) }; }
  const cdText = e => { const c = cd(e); return c.ms <= 0 ? 'now' : c.d ? `${c.d} d ${c.h} h` : `${c.h} h ${c.m} m`; };

  /* ---------- workload → hours a day */
  const TIER = (() => { const m = {}; if (AN) for (const s in AN.subjects) { const t = AN.subjects[s].tiers || {}; ['vh', 'h', 'm'].forEach(k => (t[k] || []).forEach(x => { const id = x.tid || x; if (!m[id]) m[id] = k; })); } return m; })();
  const topicHours = id => ({ vh: 1.5, h: 1.1, m: 0.8 }[TIER[id]] || 0.6);
  function workload(s) {
    let learn = 0, rev = 0, nL = 0, nVH = 0;
    coreTopics(s).forEach(id => { const t = S.topics[id]; if (!t || !t.learned) { learn += topicHours(id); nL++; if (TIER[id] === 'vh') nVH++; } else if ((t.rev || []).length < 3) rev += 0.25; });
    return { learn, rev, total: learn + rev + 2, left: nL, vh: nVH }; // +2 h for MCQs & one timed paper
  }
  function pace() {
    const uni = examList().filter(e => e.kind === 'uni' && e.date > today());
    let need = 0, cum = 0, bind = null;
    uni.forEach(e => { cum += workload(e.s).total; const d = Math.max(1, diffDays(today(), e.date)); const p = cum / d; if (p > need) { need = p; bind = e; } });
    const goal = S.goalH && S.goalH !== 'auto' ? Number(S.goalH) : Math.min(10, Math.max(3, Math.ceil(need * 2) / 2));
    return { need, goal, bind, over: need > 10 };
  }
  const focusToday = () => (X('focus', {})[today()] || 0);
  const mstatToday = () => (X('mstat', {})[today()] || { n: 0, ok: 0 });
  const learnedToday = () => Object.keys(S.topics).filter(id => S.topics[id].learned === today()).length;

  /* ---------- the coach's queue for today */
  const prioRank = id => ({ vh: 0, h: 1, m: 2 }[TIER[id]] ?? 3);
  function coachTasks() {
    const out = [], li = currentLevel(), day = C.plan[li];
    const ne = nextExam();
    dueList().slice(0, 2).forEach(([id]) => out.push({ k: 'rev', id, t: 'Revise: ' + shortName(T(id).name), d: '10-minute recall – write the headings from memory, then check', go: `#/topic/${id}/mem`, min: 15 }));
    const todays = day ? dayTopics(day).filter(id => T(id) && !learned(id)).sort((a, b) => prioRank(a) - prioRank(b)) : [];
    const pool = todays.length ? todays : SUBJ.flatMap(s => coreTopics(s)).filter(id => !learned(id)).sort((a, b) => prioRank(a) - prioRank(b));
    pool.slice(0, 3).forEach(id => out.push({ k: 'learn', id, t: 'Learn & write: ' + shortName(T(id).name), d: `${TIER[id] === 'vh' ? 'Very high priority · ' : TIER[id] === 'h' ? 'High priority · ' : ''}read the answer, close it, write the headings and points`, go: `#/topic/${id}/ans`, min: 50 }));
    const s0 = (pool[0] && subjOf(pool[0])) || (ne && ne.s) || 'CHN';
    out.splice(Math.min(out.length, 2), 0, { k: 'mcq', s: s0, t: `20 PYQ MCQs · ${SHORT[s0]}`, d: 'Quick recall – each answer shows where it came from', go: `#/mcq/${s0}/all/pyq`, min: 15 });
    if (ne && ne.kind === 'model') { const q = (M.tq || []).find(x => x.s === ne.s && !S.checks['tq:' + x.id]); if (q) out.splice(1, 0, { k: 'tq', id: (q.tids || [])[0], t: "Teacher's question: " + q.q, d: `${ne.short} model exam in ${cdText(ne)}`, go: `#/model/${ne.s}`, min: 25 }); }
    out.push({ k: 'paper', t: 'Write 1 answer under exam time', d: 'Pick one essay from a model paper – 25 minutes, then compare', go: '#/papers', min: 30 });
    return out;
  }

  /* ---------- what to avoid, motivation */
  const AVOID_ALL = ['Keep your phone in another room (or face down, silent) during every focus block.', 'No reels or YouTube between blocks – walk, stretch or drink water instead.', 'Do not re-read the same page again and again – close the book and recall.', 'Do not start "moderate" topics until every very-high-priority topic is done.', 'Avoid studying in bed – sit at a table with only today\'s book open.', 'Silence group chats during study hours; reply only in breaks.', 'Do not skip the diagram and conclusion – they carry easy marks.', 'Avoid all-nighters – sleep 7 hours; memory is fixed during sleep.', 'Do not copy notes neatly for hours – write answers from memory instead.', 'Avoid comparing your progress with friends – compare with your yesterday.'];
  const AVOID_LATE = ['No new big topics now – revise what you know and practise papers.', 'Do not stay up past midnight before an exam.', 'Avoid discussing "important questions" outside the hall – it only causes panic.'];
  function avoidToday() { const ne = nextExam(), late = ne && cd(ne).d <= 3; const base = AVOID_ALL.slice(new Date().getDate() % AVOID_ALL.length).concat(AVOID_ALL); return (late ? AVOID_LATE.slice(0, 2) : []).concat(base).slice(0, 3); }
  function coachLine(p) {
    const f = focusToday(), goalM = p.goal * 60, o = overall();
    if (f >= goalM) return `Target done – ${hm(f)} of focused study today. That is how toppers are made. Rest well, or do a few MCQs if you feel fresh.`;
    if (f > 0) return `You have done ${hm(f)} today. ${hm(goalM - f)} more and today's target is complete – you can do it!`;
    if (o.pct === 0) return 'Today is day one. Start one 50-minute block now – the hardest part is the first ten minutes.';
    return `You are ${o.pct}% prepared. One focused block now keeps you on track for full marks.`;
  }

  /* ---------- focus timer (Pomodoro) */
  const FT = () => X('ft', { mode: 'focus', dur: 50 * 6e4, end: 0, left: 0, label: '', go: '' });
  let ftWake = null, ftInt = null;
  const ftLeft = () => { const f = FT(); return f.end ? Math.max(0, f.end - Date.now()) : (f.left || f.dur); };
  const ftRunning = () => !!FT().end;
  function ftLog(ms) { if (FT().mode !== 'focus' || ms < 6e4) return; const fo = X('focus', {}); fo[today()] = Math.round((fo[today()] || 0) + ms / 6e4); award('F:' + today() + ':' + Date.now(), Math.min(20, Math.round(ms / 3e5)), true); }
  function ftStart(min, label, go, mode) {
    const f = FT(); f.mode = mode || 'focus'; f.dur = min * 6e4; f.left = 0; f.end = Date.now() + f.dur; f.label = label || (f.mode === 'focus' ? 'Focus block' : 'Break'); f.go = go || ''; f.startAt = Date.now();
    save(); ftLoop(); if (f.mode === 'focus' && navigator.wakeLock) navigator.wakeLock.request('screen').then(w => { ftWake = w; }).catch(() => { });
    toast(f.mode === 'focus' ? `Focus started – ${min} min. Phone down, notifications off.` : `Break – ${min} min. Stand up, drink water.`);
  }
  function ftPause() { const f = FT(); if (!f.end) return; f.left = Math.max(0, f.end - Date.now()); f.end = 0; save(); if (ftWake) { ftWake.release().catch(() => { }); ftWake = null; } }
  function ftResume() { const f = FT(); if (f.end) return; f.end = Date.now() + (f.left || f.dur); f.left = 0; save(); ftLoop(); }
  function ftStop() { const f = FT(); const used = f.dur - ftLeft(); if (f.mode === 'focus' && used >= 5 * 6e4) ftLog(used); f.end = 0; f.left = 0; save(); if (ftWake) { ftWake.release().catch(() => { }); ftWake = null; } }
  function ftDone() {
    const f = FT(); const wasFocus = f.mode === 'focus'; if (wasFocus) ftLog(f.dur); f.end = 0; f.left = 0; save();
    if (ftWake) { ftWake.release().catch(() => { }); ftWake = null; }
    beep(); notify(wasFocus ? 'Focus block done ✓' : 'Break over', wasFocus ? `+${Math.round(f.dur / 6e4)} min logged. Take a 10-minute break.` : 'Back to the next block – you are doing great.');
    showAlarm(wasFocus ? 'Block complete!' : 'Break is over', wasFocus ? `You studied ${Math.round(f.dur / 6e4)} minutes. Today: ${hm(focusToday())}. Take a short break now.` : 'Start the next focus block.', wasFocus ? [['Start 10-min break', 'ft-break'], ['Next 50-min block', 'ft-50']] : [['Start 50-min block', 'ft-50'], ['Start 25-min block', 'ft-25']]);
    rerender();
  }
  function ftLoop() {
    clearInterval(ftInt);
    ftInt = setInterval(() => {
      const left = ftLeft(), txt = `${pad2(Math.floor(left / 6e4))}:${pad2(Math.floor(left % 6e4 / 1e3))}`;
      document.querySelectorAll('[data-ft]').forEach(el => { el.textContent = txt; });
      const ring = document.getElementById('ft-ring'); if (ring) { const f = FT(); ring.style.setProperty('--p', String(Math.round((1 - left / f.dur) * 1000) / 10)); }
      if (ftRunning()) document.title = txt + ' · ' + (FT().mode === 'focus' ? 'Focus' : 'Break');
      if (ftRunning() && left <= 0) { clearInterval(ftInt); document.title = 'VII Sem Prep'; ftDone(); }
      if (!ftRunning()) { clearInterval(ftInt); document.title = 'VII Sem Prep'; }
    }, 1000);
  }
  document.addEventListener('visibilitychange', () => {
    const f = FT(); if (!ftRunning() || f.mode !== 'focus') return;
    if (document.hidden) { f.awayAt = Date.now(); save(); }
    else if (f.awayAt) { const away = Date.now() - f.awayAt; f.awayAt = 0; if (away > 15000) { const dz = X('distract', {}); dz[today()] = (dz[today()] || 0) + 1; save(); toast(`You left the app for ${Math.round(away / 1000)} s. Phone down – ${Math.ceil(ftLeft() / 6e4)} min left in this block.`); } }
  });
  function beep() { try { const AC = window.AudioContext || window.webkitAudioContext; if (!AC) return; const c = new AC(); [0, .35, .7].forEach(t => { const o = c.createOscillator(), g = c.createGain(); o.frequency.value = 880; o.connect(g); g.connect(c.destination); g.gain.setValueAtTime(.0001, c.currentTime + t); g.gain.exponentialRampToValueAtTime(.3, c.currentTime + t + .02); g.gain.exponentialRampToValueAtTime(.0001, c.currentTime + t + .3); o.start(c.currentTime + t); o.stop(c.currentTime + t + .32); }); if (navigator.vibrate) navigator.vibrate([200, 100, 200]); } catch (e) { /* no audio */ } }
  function notify(title, body) {
    try {
      if (!('Notification' in window) || Notification.permission !== 'granted') return;
      const o = { body, icon: 'icon-192.png', badge: 'icon-192.png', tag: 'vii-' + title };
      if (navigator.serviceWorker && navigator.serviceWorker.ready) navigator.serviceWorker.ready.then(r => r.showNotification(title, o)).catch(() => new Notification(title, o)); else new Notification(title, o);
    } catch (e) { /* notifications optional */ }
  }
  function showAlarm(title, body, acts) {
    document.querySelectorAll('.alarm').forEach(x => x.remove());
    const m = document.createElement('div'); m.className = 'modal alarm';
    m.innerHTML = `<div class="box" role="alertdialog" aria-modal="true" style="max-width:420px;text-align:center"><div class="alarm-ic">${ic('clock')}</div><h2 style="margin:.4rem 0">${esc(title)}</h2><p class="small" style="margin:0 0 14px">${esc(body)}</p><div class="row" style="justify-content:center;gap:8px">${(acts || []).map(([l, a]) => `<button class="btn sm pri" data-act="${a}">${esc(l)}</button>`).join('')}<button class="btn sm" data-act="closemodal">Close</button></div></div>`;
    document.body.appendChild(m);
  }

  /* ---------- reminders / in-app alarms */
  const REM = () => X('rem', [{ id: 'r1', t: '06:00', l: 'Start your first focus block', on: true }, { id: 'r2', t: '14:00', l: 'Afternoon block – MCQs and one written answer', on: true }, { id: 'r3', t: '19:00', l: 'Evening revision – the 1-3-7 rule', on: true }, { id: 'r4', t: '22:15', l: '10 quick MCQs, then sleep', on: false }]);
  function remCheck() {
    const d = new Date(), hhmm = pad2(d.getHours()) + ':' + pad2(d.getMinutes()), fired = X('remFired', {});
    REM().forEach(r => { const k = today() + ':' + r.id; if (r.on && r.t === hhmm && !fired[k]) { fired[k] = 1; save(); beep(); notify('Study reminder', r.l); showAlarm('⏰ ' + r.t + ' reminder', r.l, [['Start 50-min focus', 'ft-50'], ['Open today\'s plan', 'go-home']]); } });
    const ne = nextExam(); if (ne) { const k = 'ex:' + ne.date + ne.kind; const c = cd(ne); if (c.d === 0 && c.h < 14 && d.getHours() >= 20 && !fired[k]) { fired[k] = 1; save(); notify(ne.label + ' tomorrow', 'Light revision only. Pack hall ticket, pens, pencil, eraser, scale. Sleep by 10:30.'); } }
    Object.keys(fired).forEach(k => { if (k.slice(0, 10) < addDays(today(), -3) && /^\d{4}/.test(k)) delete fired[k]; });
  }
  function syncNativeReminders() {
    try { if (window.VIIApp && typeof window.VIIApp.setReminders === 'function') window.VIIApp.setReminders(JSON.stringify({ rem: REM().filter(r => r.on).map(r => ({ t: r.t, l: r.l })), exams: examList().map(e => ({ d: e.date, t: e.t, l: e.label })) })); } catch (e) { /* optional */ }
  }
  setInterval(remCheck, 20000); setTimeout(remCheck, 3000); setTimeout(syncNativeReminders, 1500);
  if (ftRunning()) ftLoop();
  function remCard() {
    const perm = 'Notification' in window ? Notification.permission : 'unsupported';
    return `<div class="card" id="reminders"><div class="row between"><h2 style="margin:0">${ic('clock')} Reminders & alarms</h2>${perm === 'granted' ? '<span class="chip ok">Notifications on</span>' : perm === 'unsupported' ? '' : `<button class="btn sm pri" data-act="notif-on">Allow notifications</button>`}</div>
      <p class="tiny muted" style="margin:6px 0 10px">${window.VIIApp && window.VIIApp.setReminders ? 'The Android app rings these even when it is closed.' : 'Alarms ring while the app is open (keep it open in a tab, or install the Android app for alarms when it is closed).'}</p>
      ${REM().map(r => `<div class="rem-row"><label class="tgl"><input type="checkbox" data-rem-on="${r.id}" ${r.on ? 'checked' : ''}><span></span></label><input type="time" value="${esc(r.t)}" data-rem-t="${r.id}" aria-label="Reminder time"><input type="text" value="${esc(r.l)}" data-rem-l="${r.id}" aria-label="Reminder message"><button class="iconbtn" data-act="rem-del" data-id="${r.id}" aria-label="Delete reminder">${ic('close')}</button></div>`).join('')}
      <div class="row" style="margin-top:8px"><button class="btn sm" data-act="rem-add">+ Add reminder</button><button class="btn sm" data-act="rem-test">Test alarm</button></div></div>`;
  }

  /* ---------- my own plan */
  const MYP = () => { const m = X('myplan', {}); return m[today()] || (m[today()] = []); };
  function myPlanCard() {
    const L = MYP();
    return `<div class="card"><div class="row between"><h2 style="margin:0">${ic('edit')} My own plan for today</h2><span class="small muted">${L.filter(x => x.done).length}/${L.length}</span></div>
      <div class="myplan">${L.map((x, i) => `<div class="mp-row ${x.done ? 'done' : ''}"><label class="chk ${x.done ? 'done' : ''}"><input type="checkbox" data-mp="${i}" ${x.done ? 'checked' : ''}><span class="tx">${esc(x.x)}</span></label><button class="iconbtn" data-act="mp-del" data-id="${i}" aria-label="Remove">${ic('close')}</button></div>`).join('') || '<p class="tiny muted" style="margin:6px 0">Add your own targets – e.g. "Finish PPH answer", "30 OBG MCQs", "Revise BMW colour codes".</p>'}</div>
      <form class="row" id="mpForm" style="margin-top:8px;flex-wrap:nowrap"><input type="text" id="mpIn" placeholder="Add a task for today…" aria-label="New task" style="flex:1"><button class="btn sm pri" type="submit">Add</button></form></div>`;
  }

  /* ---------- HOME (coach, v6 – replaced by the bento home in v7) */
  function vHome6() {
    const o = overall(), p = pace(), ne = nextExam(), hr = new Date().getHours(), hi = hr < 12 ? 'Good morning' : hr < 17 ? 'Good afternoon' : 'Good evening';
    const f = focusToday(), goalM = p.goal * 60, fp = Math.min(100, Math.round(f / goalM * 100)), ms = mstatToday(), tasks = coachTasks(), first = tasks[0];
    const run = ftRunning(), dz = (X('distract', {})[today()] || 0);
    let h = `<section class="coach-hero"><div class="ch-top"><div class="ch-txt"><div class="hi">${hi}</div>${ne ? `<h1><span class="cd" data-cd="${ne.date}T${ne.t}">${esc(cdText(ne))}</span> to ${esc(ne.label)}</h1><div class="small">${fmt(ne.date, { weekday: 'long', day: 'numeric', month: 'short' })} · ${ne.kind === 'model' ? '1–3 PM' : '10 AM – 1 PM'}</div>` : '<h1>Exams complete 🎓</h1>'}</div>
      <div class="ring sm">${ringSvg(o.pct, 92, 9)}<div class="val"><div><b>${o.pct}%</b><br><span>ready</span></div></div></div></div>
      <div class="ch-goal"><div class="row between"><b>Today's target: ${p.goal} h of focused study</b><span class="mono">${hm(f)} done</span></div><div class="bar big"><i style="width:${fp}%"></i></div>
      <div class="ch-stats"><span>${ic('check')} ${learnedToday()} topic${learnedToday() === 1 ? '' : 's'} learned</span><span>${ic('quiz')} ${ms.n} MCQs · ${ms.n ? Math.round(ms.ok / ms.n * 100) : 0}%</span><span>${ic('flame')} ${streak()} day streak</span>${dz ? `<span>${ic('eye')} left app ${dz}×</span>` : ''}</div></div>
      <p class="ch-line">${esc(coachLine(p))}</p></section>`;
    if (run) { const ft = FT(); h += `<a class="ft-live" href="#/focus"><span class="dot"></span><b data-ft>${'--:--'}</b><span>${esc(ft.mode === 'focus' ? ft.label : 'Break')}</span><span class="small">Tap to open</span></a>`; }
    if (first) h += `<div class="card now-card"><div class="eyebrow">Start this now</div><h2>${esc(first.t)}</h2><p class="small muted" style="margin:.2rem 0 .7rem">${esc(first.d)}</p><div class="row"><button class="btn pri" data-act="ft-task" data-min="${first.min}" data-label="${esc(first.t)}" data-go2="${esc(first.go)}">${ic('play')} Start ${first.min}-min focus</button><a class="btn" href="${first.go}">Open</a></div></div>`;
    h += `<div class="card"><h2 style="margin:0 0 6px">${ic('list')} Then, in this order</h2><ol class="queue">${tasks.slice(1, 6).map(t => `<li><a href="${t.go}"><b>${esc(t.t)}</b><span class="tiny muted">${esc(t.d)} · ${t.min} min</span></a><button class="iconbtn" data-act="ft-task" data-min="${t.min}" data-label="${esc(t.t)}" data-go2="${esc(t.go)}" aria-label="Start timer for this task">${ic('play')}</button></li>`).join('')}</ol>
      <p class="tiny muted" style="margin:8px 0 0">${p.bind ? `Why ${p.goal} h? About ${Math.round(p.need * 10) / 10} h a day is needed to finish every remaining topic, MCQs and one timed paper before ${esc(p.bind.label)} (${fmt(p.bind.date)}).` : ''}${p.over ? ' That is more than 10 h – study the very-high and high priority topics first and skip "moderate" ones.' : ''} <a href="#/focus">Change target →</a></p></div>`;
    h += `<div class="hgrid">${[['#/level/' + (C.plan[currentLevel()] || {}).date, 'map', "Today's level", 'v'], ['#/focus', 'clock', 'Focus timer', 'o'], ['#/mcq', 'quiz', 'MCQ practice', 'g'], ['#/papers', 'edit', 'Model papers', 'p'], ['#/predict/CHN', 'target', 'Predicted', 'v'], ['#/pyq/CHN/ESSAY', 'file', 'PYQ bank', 'b'], ['#/inc/CHN', 'book', 'INC syllabus', 't'], ['#/glossary', 'brain', 'Glossary', 'o']].map(([g, i, l, c]) => `<button class="qtile" data-go="${g}"><span class="ti ${c}">${ic(i)}</span><span>${l}</span></button>`).join('')}</div>`;
    h += `<div class="card exams-mini"><div class="row between"><h3 style="margin:0">${ic('clock')} Exams</h3><a class="small" href="#/sprint">Full plan →</a></div><div class="exrow">${examList().map(e => `<div class="exam-chip ${e.kind} ${e.date < today() ? 'done' : e.date === today() ? 'today' : ''}"><b>${parse(e.date).getDate()}</b><span>${esc(fmt(e.date, { month: 'short' }))} · ${e.kind === 'model' ? 'Model' : 'Univ.'}</span><i>${esc(e.short)}</i><em>${e.date < today() ? 'Done' : e.date === today() ? 'Today' : 'in ' + diffDays(today(), e.date) + ' d'}</em></div>`).join('')}</div></div>`;
    h += `<div class="card avoid"><h3 style="margin:0 0 6px">${ic('eye')} Avoid today</h3><ul>${avoidToday().map(x => `<li>${esc(x)}</li>`).join('')}</ul></div>`;
    h += myPlanCard();
    h += `<div class="grid g3">` + SUBJ.map(s => { const ids = coreTopics(s), l = ids.filter(learned).length, pc = ids.length ? Math.round(l / ids.length * 100) : 0, w = workload(s); return `<a class="card s-${s} subj-mini" href="#/syllabus/${s}"><div class="row between">${subjChip(s)}<span class="mono small">${pc}%</span></div><div class="bar" style="margin-top:8px"><i style="width:${pc}%;background:var(--c)"></i></div><div class="tiny muted" style="margin-top:6px">${l}/${ids.length} topics · ~${Math.round(w.learn)} h left${w.vh ? ` · ${w.vh} very-high left` : ''}</div></a>`; }).join('') + `</div>`;
    h += `<div class="motivate"><div class="q">“${esc(QUOTES[new Date().getDate() % QUOTES.length])}”</div><p class="small" style="margin:0">${esc(motivation(o.pct))}</p></div>`;
    h += `<p class="tiny muted center" style="margin:14px 0 4px"><a href="#/settings">${ic('gear')} Settings, backup & theme</a> · <a href="#/focus#reminders">Reminders</a></p>`;
    if (!IN_APP && /Android/i.test(navigator.userAgent)) h += `<a class="card soft row" style="text-decoration:none;color:inherit;align-items:center" href="${APK}" rel="noopener">${ic('download')}<span style="flex:1"><b>Get the Android app</b><br><span class="small muted">Alarms that ring when closed, home-screen widgets, offline</span></span>${ic('arrowr')}</a>`;
    return h;
  }
  setInterval(() => { document.querySelectorAll('[data-cd]').forEach(el => { const [d, t] = el.dataset.cd.split('T'); el.textContent = cdText({ date: d, t }); }); }, 30000);

  /* ---------- FOCUS page */
  function vFocus() {
    const f = FT(), run = ftRunning(), left = ftLeft(), p = pace(), fo = X('focus', {}), dz = X('distract', {});
    const days = [...Array(7)].map((_, i) => addDays(today(), i - 6)), max = Math.max(60, ...days.map(d => fo[d] || 0), p.goal * 60);
    let h = `<div class="card focus-card ${f.mode}"><div class="eyebrow">${f.mode === 'focus' ? 'Focus block' : 'Break'}${f.label ? ' · ' + esc(f.label.slice(0, 60)) : ''}</div>
      <div class="ft-ring" id="ft-ring" style="--p:${Math.round((1 - left / f.dur) * 1000) / 10}"><div class="ft-in"><b data-ft>${pad2(Math.floor(left / 6e4))}:${pad2(Math.floor(left % 6e4 / 1e3))}</b><span>${run ? 'running' : f.left ? 'paused' : 'ready'}</span></div></div>
      <div class="row center" style="gap:8px;margin-top:12px">${run ? `<button class="btn" data-act="ft-pause">Pause</button>` : f.left ? `<button class="btn pri" data-act="ft-resume">${ic('play')} Resume</button>` : `<button class="btn pri" data-act="ft-preset" data-min="${Math.round(f.dur / 6e4)}" data-mode="${f.mode}">${ic('play')} Start ${Math.round(f.dur / 6e4)}-min ${f.mode === 'focus' ? 'focus' : 'break'}</button>`}${run || f.left ? `<button class="btn" data-act="ft-stop">Stop & log</button>` : ''}${f.go ? `<a class="btn" href="${esc(f.go)}">Open task</a>` : ''}<button class="btn" data-act="ft-full">${ic('expand')} Full-screen focus</button></div>
      <div class="row center" style="gap:6px;margin-top:12px">${[[25, 'focus'], [50, 'focus'], [90, 'focus'], [5, 'break'], [10, 'break']].map(([m, md]) => `<button class="chip ${md === 'break' ? '' : 'br'}" data-act="ft-preset" data-min="${m}" data-mode="${md}">${m} min ${md === 'break' ? 'break' : 'focus'}</button>`).join('')}</div></div>`;
    h += `<div class="card"><h2 style="margin:0 0 8px">${ic('chart')} Your study hours</h2><div class="row between small"><span>Today <b>${hm(fo[today()] || 0)}</b> of ${p.goal} h</span><span>This week <b>${hm(days.reduce((a, d) => a + (fo[d] || 0), 0))}</b></span></div>
      <div class="hbars">${days.map(d => `<div class="hb ${d === today() ? 'cur' : ''}"><i style="height:${Math.round((fo[d] || 0) / max * 100)}%"></i><span>${fmt(d, { weekday: 'narrow' })}</span><em>${fo[d] ? Math.round(fo[d] / 6) / 10 : ''}</em></div>`).join('')}</div>
      <div class="row" style="margin-top:10px"><label class="small" for="goalH"><b>Daily target</b></label><select id="goalH">${['auto', 3, 4, 5, 6, 7, 8, 9, 10].map(v => `<option value="${v}" ${String(S.goalH || 'auto') === String(v) ? 'selected' : ''}>${v === 'auto' ? 'Auto (' + Math.min(10, Math.max(3, Math.ceil(p.need * 2) / 2)) + ' h – coach)' : v + ' h a day'}</option>`).join('')}</select></div>
      ${(dz[today()] || 0) ? `<p class="tiny muted" style="margin:8px 0 0">You left the app ${dz[today()]} time(s) during focus today. Put the phone face down or in another room.</p>` : ''}</div>`;
    h += `<div class="card soft"><h3 style="margin:0 0 6px">${ic('bulb')} Beat phone distraction</h3><ol class="small" style="margin:0;padding-left:1.2rem"><li>Turn on Do Not Disturb / Focus mode before you press Start.</li><li>Keep the phone out of reach – use this timer on a laptop, or start it and turn the phone face down.</li><li>Write a "later" list – any urge to check something goes on paper, not on the phone.</li><li>After each block, a 5–10 minute break away from screens.</li><li>Four blocks = one long 30-minute break. Two to three rounds a day is a topper's day.</li></ol></div>`;
    h += remCard();
    return h;
  }

  /* ---------- MCQ PRACTICE */
  const mkey = x => x.s + ':' + hashSeed(x.q + '|' + x.o.join('|')).toString(36);
  const MKIND = { pyq: 'PYQ', notes: 'Your CHN notes', app: 'Practice', pred: 'Predicted 2027' };
  const unitsOf = s => C.subjects[s].units;
  function mcqStats(list) { const r = X('mres', {}); let done = 0, ok = 0; list.forEach(x => { const v = r[mkey(x)]; if (v != null) { done++; if (v) ok++; } }); return { done, ok, n: list.length }; }
  function vMcqHome(s) {
    s = C.subjects[s] ? s : (nextExam() || {}).s || 'CHN';
    const all = MB.filter(x => x.s === s), st = mcqStats(all), pyqN = all.filter(x => x.k === 'pyq').length, wr = all.filter(x => X('mres', {})[mkey(x)] === 0).length;
    let h = `<div class="sticky">${subjSeg('mcq', s)}</div><div class="phead s-${s}"><div class="pt"><div class="eyebrow">MCQ bank · works offline</div><h1>${esc(SHORT[s])} MCQs</h1><p class="small">${all.length} questions with answer keys · ${pyqN} from previous university papers (source shown on each)</p>
      <div class="row" style="margin-top:8px"><a class="btn pri" href="#/mcq/${s}/all/mix">${ic('play')} Mixed 20</a><a class="btn" href="#/mcq/${s}/all/pyq">PYQ only</a>${wr ? `<a class="btn" href="#/mcq/${s}/all/wrong">Wrong ones (${wr})</a>` : ''}</div>
      <div class="tiny" style="margin-top:8px">${st.done}/${st.n} attempted · ${st.done ? Math.round(st.ok / st.done * 100) : 0}% correct</div></div>${ILL('predict')}</div>`;
    h += `<div class="sec-title"><h2>Chapter-wise</h2><span class="small muted">Tap a mode to start</span></div>`;
    unitsOf(s).forEach((u, i) => {
      const L = all.filter(x => x.u === i); if (!L.length) return; const ss = mcqStats(L), py = L.filter(x => x.k === 'pyq').length, w = L.filter(x => X('mres', {})[mkey(x)] === 0).length, pc = ss.done ? Math.round(ss.ok / ss.done * 100) : null;
      h += `<div class="card unit-mcq"><div class="row between" style="flex-wrap:nowrap;gap:10px"><div style="min-width:0"><b>${esc(u.name)}</b><div class="tiny muted">${L.length} MCQs · ${py} PYQ · ${ss.done} done${pc != null ? ` · <b class="${pc >= 70 ? 'ok-t' : 'bad-t'}">${pc}%</b>` : ''}</div></div><span class="mono small">${ss.done}/${L.length}</span></div><div class="bar" style="margin:6px 0 8px"><i style="width:${Math.round(ss.done / L.length * 100)}%"></i></div>
        <div class="row" style="gap:6px"><a class="chip br" href="#/mcq/${s}/${i}/mix">All</a>${py ? `<a class="chip" href="#/mcq/${s}/${i}/pyq">PYQ only (${py})</a>` : ''}<a class="chip" href="#/mcq/${s}/${i}/new">Not tried</a>${w ? `<a class="chip hot" href="#/mcq/${s}/${i}/wrong">Wrong (${w})</a>` : ''}</div></div>`;
    });
    return h;
  }
  let MQ = null;
  function mqBuild(s, u, mode) {
    const r = X('mres', {});
    let L = MB.filter(x => x.s === s && (u === 'all' || x.u === Number(u)));
    if (mode === 'pyq') L = L.filter(x => x.k === 'pyq'); else if (mode === 'wrong') L = L.filter(x => r[mkey(x)] === 0); else if (mode === 'new') L = L.filter(x => r[mkey(x)] == null);
    L = shuffle(L, Date.now() % 100000 + 7);
    if (mode === 'mix' || mode === 'pyq') L = L.sort((a, b) => (r[mkey(a)] == null ? 0 : r[mkey(a)] ? 2 : 1) - (r[mkey(b)] == null ? 0 : r[mkey(b)] ? 2 : 1));
    return { key: [s, u, mode].join('/'), list: L.slice(0, Number(S.mqLen || 20)), i: 0, ans: {}, ok: 0 };
  }
  function mqSrc(x) {
    if (x.k === 'pyq') return `<span class="chip pyq">PYQ</span> ${esc((x.src || []).join(' · '))}${x.ref ? ` <span class="tiny muted">· ${esc(x.ref)}</span>` : ''}`;
    if (x.k === 'notes') return `<span class="chip">From your CHN MCQ notes</span> <span class="tiny muted">${esc(x.ref || '')}</span>`;
    if (x.k === 'pred') return `<span class="chip br">Predicted paper 2027</span>`;
    return `<span class="chip">Practice question</span> <span class="tiny muted">written for this app</span>`;
  }
  function vMcq(s, u, mode) {
    if (!C.subjects[s]) return vMcqHome();
    if (u == null) return vMcqHome(s);
    mode = mode || 'mix';
    const key = [s, u, mode].join('/'); if (!MQ || MQ.key !== key) MQ = mqBuild(s, u, mode);
    const L = MQ.list, uname = u === 'all' ? 'All chapters' : (unitsOf(s)[u] || {}).name || '';
    let h = `<div class="row between"><a class="btn sm" href="#/mcq/${s}">${ic('arrowl')} ${esc(SHORT[s])} chapters</a><span class="mono small">${MQ.ok}/${Object.keys(MQ.ans).length} correct · Q ${Math.min(MQ.i + 1, L.length)}/${L.length}</span></div>
      <div class="tiny muted" style="margin:8px 2px">${subjChip(s)} ${esc(uname)} · ${{ mix: 'Mixed', pyq: 'PYQ only', wrong: 'Wrong ones', new: 'Not tried yet' }[mode] || mode}</div>`;
    if (!L.length) return h + `<div class="card empty">${mode === 'wrong' ? 'No wrong answers here – well done!' : 'Nothing left in this mode.'} <a href="#/mcq/${s}">Choose another chapter</a></div>`;
    if (MQ.i >= L.length) {
      const n = Object.keys(MQ.ans).length, pc = n ? Math.round(MQ.ok / n * 100) : 0;
      return h + `<div class="card center"><div class="big-score">${MQ.ok}/${n}</div><p>${pc >= 80 ? 'Excellent! You are exam-ready on this chapter.' : pc >= 60 ? 'Good – redo the wrong ones once more.' : 'Keep going – read the topic answer, then retry the wrong ones.'}</p><div class="row center"><button class="btn pri" data-act="mq-again">Another ${L.length}</button><a class="btn" href="#/mcq/${s}/${u}/wrong">Retry wrong</a><a class="btn" href="#/mcq/${s}">Chapters</a></div></div>`;
    }
    const x = L[MQ.i], a = MQ.ans[MQ.i];
    h += `<div class="card mq-card"><div class="q">${esc(x.q)}</div><div class="mq-opts">${x.o.map((o, j) => { const cls = a == null ? '' : j === x.a ? 'right' : j === a ? 'wrong' : 'dim'; return `<button class="opt ${cls}" data-act="mq-ans" data-j="${j}" ${a != null ? 'disabled' : ''}><span class="l">${String.fromCharCode(65 + j)}</span><span>${esc(o)}</span></button>`; }).join('')}</div>`;
    if (a != null) h += `<div class="mq-fb ${a === x.a ? 'ok' : 'no'}"><b>${a === x.a ? '✓ Correct' : '✗ Correct answer: ' + String.fromCharCode(65 + x.a) + '. ' + esc(x.o[x.a])}</b>${x.why ? `<p class="small" style="margin:4px 0 0">${esc(x.why)}</p>` : ''}<div class="small" style="margin-top:6px">Source: ${mqSrc(x)}</div>${x.t && T(x.t) ? `<a class="tiny" href="#/topic/${x.t}/ans">Revise: ${esc(shortName(T(x.t).name))} →</a>` : ''}</div><div class="row" style="justify-content:flex-end;margin-top:10px"><button class="btn pri" data-act="mq-next">${MQ.i + 1 >= L.length ? 'See score' : 'Next question'} →</button></div>`;
    else h += `<div class="tiny muted" style="margin-top:8px">Source shown after you answer.</div>`;
    h += `</div><div class="row center small" style="gap:6px"><span class="muted">Questions per round</span>${[10, 20, 50].map(n => `<button class="chip ${Number(S.mqLen || 20) === n ? 'br' : ''}" data-act="mq-len" data-n="${n}">${n}</button>`).join('')}</div>`;
    return h;
  }

  /* ---------- PRACTICE hub & MODEL PAPERS */
  function vPractice() {
    let h = `<div class="phead"><div class="pt"><div class="eyebrow">Practice</div><h1>Practise like the exam</h1><p class="small">MCQs for every chapter, model papers built from your teachers' questions, mocks with a timer.</p></div>${ILL('model')}</div>`;
    h += `<div class="grid g3">${SUBJ.map(s => { const L = MB.filter(x => x.s === s), st = mcqStats(L); return `<a class="card s-${s}" href="#/mcq/${s}"><div class="row between">${subjChip(s)}<span class="mono small">${st.done}/${L.length}</span></div><h3 style="margin:.4rem 0 .1rem">${esc(SHORT[s])} MCQ bank</h3><div class="tiny muted">${L.filter(x => x.k === 'pyq').length} PYQ · ${st.done ? Math.round(st.ok / st.done * 100) + '% correct' : 'not started'}</div></a>`; }).join('')}</div>`;
    h += `<div class="sec-title"><h2>${ic('edit')} Model exam sample papers</h2><a class="small" href="#/papers">All →</a></div>` + papersList();
    h += `<div class="grid g2"><a class="card" href="#/model/CHN"><h3 style="margin:0">${ic('list')} Teacher's questions</h3><p class="tiny muted" style="margin:.3rem 0 0">${tqProgress().done}/${tqProgress().total} prepared · linked to answers</p></a><a class="card" href="#/mocks"><h3 style="margin:0">${ic('clock')} Mock papers (3 h)</h3><p class="tiny muted" style="margin:.3rem 0 0">University pattern with a timer</p></a></div>`;
    return h;
  }
  function papersList() {
    return `<div class="grid g2">${MPAP.map(p => { const st = X('pstat', {})[p.id] || {}; return `<a class="card s-${p.s} paper-card" href="#/paper/${p.id}"><div class="row between">${subjChip(p.s)}${st.done ? `<span class="chip ok">Done${st.score ? ' · ' + esc(st.score) + '/' + p.marks : ''}</span>` : '<span class="chip">Not written</span>'}</div><h3 style="margin:.4rem 0 .1rem">${esc(p.title)}</h3><div class="tiny muted">${p.marks} marks · ${p.secs.length} sections</div></a>`; }).join('')}</div>`;
  }
  function vPapers() { return `<div class="phead"><div class="pt"><div class="eyebrow">Model exam · 4–6 Jan</div><h1>Sample question papers</h1><p class="small">Built in the DRMGR-ERI pattern from your teachers' question lists and the most repeated PYQs. Write one under time, then open the answers.</p></div>${ILL('model')}</div>` + papersList(); }
  let paperUI = { key: false };
  function vPaper(id) {
    const p = MPAP.find(x => x.id === id); if (!p) return vPapers();
    const st = X('pstat', {})[id] || {}, pt = X('ptimer', {})[id] || {}, left = pt.end ? Math.max(0, pt.end - Date.now()) : pt.left != null ? pt.left : (pt.dur || 0);
    let h = `<div class="row between"><a class="btn sm" href="#/papers">${ic('arrowl')} Papers</a><label class="small row" style="gap:6px"><input type="checkbox" id="paperKey" ${paperUI.key ? 'checked' : ''}> Show MCQ answers</label></div>
      <div class="card paper s-${p.s}"><div class="center"><div class="eyebrow">DRMGR-ERI pattern · sample</div><h1 style="margin:.2rem 0">${esc(p.title)}</h1><div class="small muted">Max marks ${p.marks}${p.s === 'NR' ? ' · Section A 55 + Section B 20' : ''}</div><p class="tiny muted">${esc(p.note)}</p></div>
      <div class="row center" style="gap:6px">${pt.end ? `<b class="mono" data-ptimer="${id}">${fmtTime(left)}</b><button class="btn sm" data-act="pt-stop" data-id="${id}">Stop timer</button>` : `<button class="btn sm pri" data-act="pt-start" data-id="${id}" data-h="2">${ic('clock')} 2-hour timer (model exam)</button><button class="btn sm" data-act="pt-start" data-id="${id}" data-h="3">3-hour timer</button>`}</div>`;
    p.secs.forEach(sec => {
      h += `<div class="psec"><div class="row between"><h3>${esc(sec.t)}</h3><span class="mono small">${esc(sec.m)}</span></div>`;
      sec.items.forEach((it, i) => {
        if (sec.kind === 'mcq') h += `<div class="pitem"><b>${i + 1}.</b> ${esc(it.q)}<div class="popts">${it.opts.map((o, j) => `<span class="${paperUI.key && j === it.ans ? 'right' : ''}">${String.fromCharCode(97 + j)}) ${esc(o)}</span>`).join('')}</div>${paperUI.key && it.src ? `<div class="tiny muted">Source: ${esc(it.src)}</div>` : ''}</div>`;
        else h += `<div class="pitem"><b>${i + 1}.</b> <span style="white-space:pre-line">${esc(it.q)}</span>${it.tid && A[it.tid] ? ` <button class="btn sm" data-act="open-q-ans" data-tid="${it.tid}" data-q="${esc(it.q)}" data-cat="${esc(sec.t.replace(/^.*?\. /, ''))}" data-src="${esc(p.title + (it.src ? ' · PYQ ' + it.src : it.tq ? " · teacher's list" : ''))}">Answer</button>` : ''}</div>`;
      });
      h += `</div>`;
    });
    h += `<div class="row" style="margin-top:12px;gap:8px"><label class="chk ${st.done ? 'done' : ''}"><input type="checkbox" id="paperDone" data-id="${id}" ${st.done ? 'checked' : ''}><span class="tx">I wrote this paper</span></label><input type="text" inputmode="numeric" id="paperScore" data-id="${id}" value="${esc(st.score || '')}" placeholder="My score" style="width:7rem"></div></div>`;
    return h;
  }
  setInterval(() => { document.querySelectorAll('[data-ptimer]').forEach(el => { const t = X('ptimer', {})[el.dataset.ptimer]; if (!t || !t.end) return; const l = Math.max(0, t.end - Date.now()); el.textContent = fmtTime(l); if (l <= 0) { t.end = 0; save(); beep(); showAlarm('Time is up', 'Stop writing. Now check your answers against the app.', []); } }); }, 1000);

  /* ---------- INC SYLLABUS */
  const SYLK = { CHN: 'CHN', NR: 'NR', OBG: 'OBG', OBG1: 'OBG1' }, SYLN = { CHN: 'CHN II', NR: 'NR & S', OBG: 'OBG II', OBG1: 'OBG I' };
  function vInc(k) {
    if (!SYL) return '<div class="card empty">Syllabus not loaded.</div>';
    k = SYL[k] ? k : 'CHN'; const sb = SYL[k], tick = X('syl', {});
    let tot = 0, done = 0; sb.units.forEach((u, ui) => u.items.forEach((it, ii) => { if (it[0] >= 0) { tot++; if (tick[k + ':' + ui + ':' + ii]) done++; } }));
    let h = `<div class="sticky"><div class="seg" role="tablist">${Object.keys(SYLK).map(x => `<button role="tab" aria-selected="${x === k}" data-go="#/inc/${x}">${SYLN[x]}</button>`).join('')}</div></div>
      <div class="phead s-${k.slice(0, 3)}"><div class="pt"><div class="eyebrow">Indian Nursing Council · B.Sc. Nursing 2021 · ${esc(sb.sem)}</div><h1>${esc(sb.name)}</h1><p class="small">${esc(sb.theory)}${sb.practicum ? ' · Practicum: ' + esc(sb.practicum) : ''}</p><div class="bar" style="margin-top:8px"><i style="width:${tot ? Math.round(done / tot * 100) : 0}%"></i></div><div class="tiny" style="margin-top:4px">${done}/${tot} syllabus points ticked</div></div>${ILL(k.slice(0, 3))}</div>`;
    if (sb.desc || (sb.comp || []).length) h += `<details class="card"><summary style="cursor:pointer;font-weight:800">${ic('target')} Course description & competencies</summary>${sb.desc ? `<p class="small">${esc(sb.desc)}</p>` : ''}${(sb.comp || []).length ? `<ol class="small">${sb.comp.map(c => `<li>${esc(c)}</li>`).join('')}</ol>` : ''}</details>`;
    sb.units.forEach((u, ui) => {
      const pts = u.items.map((it, ii) => [it, ii]).filter(([it]) => it[0] >= 0), dn = pts.filter(([, ii]) => tick[k + ':' + ui + ':' + ii]).length;
      h += `<details class="card inc-unit" ${ui === 0 ? 'open' : ''}><summary><div class="row between" style="flex-wrap:nowrap;gap:8px"><div style="min-width:0"><span class="chip br">Unit ${esc(u.u)}</span> <b>${esc(u.title)}</b><div class="tiny muted">${esc(u.hrs)}${pts.length ? ` · ${dn}/${pts.length} ticked` : ''}</div></div><span class="mono small">${pts.length ? Math.round(dn / pts.length * 100) : 0}%</span></div></summary>`;
      if (u.out) h += `<p class="tiny muted" style="margin:6px 0"><b>Learning outcome:</b> ${esc(u.out)}</p>`;
      h += `<div class="inc-items">${u.items.map((it, ii) => it[0] < 0 ? `<div class="inc-sub">${esc(it[1])}</div>` : `<label class="chk inc-l${Math.min(2, it[0])} ${tick[k + ':' + ui + ':' + ii] ? 'done' : ''}"><input type="checkbox" data-syl="${k}:${ui}:${ii}" ${tick[k + ':' + ui + ':' + ii] ? 'checked' : ''}><span class="tx">${esc(it[1])}</span></label>`).join('')}</div>`;
      if ((u.tids || []).length) h += `<div class="row" style="margin-top:8px;gap:6px"><span class="tiny muted">Study in the app:</span>${u.tids.filter(T).map(t => `<a class="chip ${learned(t) ? 'ok' : 'br'}" href="#/topic/${t}">${learned(t) ? '✓ ' : ''}${esc(shortName(T(t).name).slice(0, 34))}</a>`).join('')}</div>`;
      h += `</details>`;
    });
    h += `<p class="tiny muted">${esc(SYL._src || '')}${k === 'OBG1' ? ' OBG I (VI semester) is examined together with OBG II in the VII-semester university paper.' : ''}</p>`;
    return h;
  }

  /* ---------- GLOSSARY & tap-to-define */
  const GL = FMK.gloss || [];
  const GLMAP = new Map(GL.map(g => [g.t.toLowerCase(), g]));
  let GLRE = null;
  function glRegex() {
    if (GLRE) return GLRE;
    const terms = GL.map(g => g.t).filter(t => t.length >= 3 && t.length <= 40 && !/^(the|and|for|use|all|one|age)$/i.test(t)).sort((a, b) => b.length - a.length);
    GLRE = terms.length ? new RegExp('(^|[^A-Za-z0-9])(' + terms.map(t => t.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')).join('|') + ')(?=$|[^A-Za-z0-9])', 'gi') : null;
    return GLRE;
  }
  function termify(html, maxN) {
    const re = glRegex(); if (!re) return html;
    const seen = new Set(); let n = 0, skip = 0;
    return html.split(/(<[^>]+>)/).map(part => {
      if (part[0] === '<') { if (/^<(a|button|h[1-4]|summary|th|svg|text|code|pre|script|style|textarea|select|option)\b/i.test(part)) skip++; else if (/^<\/(a|button|h[1-4]|summary|th|svg|text|code|pre|script|style|textarea|select|option)>/i.test(part)) skip = Math.max(0, skip - 1); return part; }
      if (skip || n >= (maxN || 60)) return part;
      return part.replace(re, (m, pre, term) => { const g = GLMAP.get(term.toLowerCase()); if (!g || seen.has(g.t) || n >= (maxN || 60)) return m; if (term === term.toLowerCase() && g.t !== g.t.toLowerCase() && g.t.length <= 5) return m; seen.add(g.t); n++; return `${pre}<button class="term" data-act="term" data-t="${esc(g.t)}">${term}</button>`; });
    }).join('');
  }
  function openDiagram(fig) {
    const svgEl = fig.querySelector('svg'); if (!svgEl) return;
    const cap = (fig.querySelector('.cap') || {}).textContent || 'Diagram';
    const m = document.createElement('div'); m.className = 'dgv';
    m.innerHTML = `<div class="dgv-top"><b>${esc(cap)}</b><div class="dgv-btns"><button class="iconbtn sm" data-z="-1" aria-label="Zoom out">−</button><button class="iconbtn sm" data-z="1" aria-label="Zoom in">+</button><button class="iconbtn sm" data-act="closemodal" aria-label="Close">${ic('close')}</button></div></div><div class="dgv-body"><div class="dgv-in" style="width:100%">${svgEl.outerHTML}</div></div>`;
    let z = window.innerWidth < 700 ? 1.8 : 1;
    const inn = m.querySelector('.dgv-in'); const setZ = () => { inn.style.width = (z * 100) + '%'; };
    setZ();
    m.addEventListener('click', e => { const b = e.target.closest('[data-z]'); if (b) { z = Math.min(4, Math.max(1, z + (+b.dataset.z) * .5)); setZ(); } });
    document.body.appendChild(m);
  }
  function openTerm(t) {
    const g = GLMAP.get(String(t).toLowerCase()); if (!g) return;
    const m = document.createElement('div'); m.className = 'modal';
    m.innerHTML = `<div class="box term-box" role="dialog" aria-modal="true" style="max-width:440px"><div class="eyebrow">Meaning</div><h2 style="margin:.2rem 0 .5rem">${esc(g.t)}</h2><p style="margin:0 0 12px;line-height:1.55">${esc(g.m)}</p><div class="row" style="justify-content:flex-end;gap:8px">${g.tid && T(g.tid) ? `<a class="btn sm" href="#/topic/${g.tid}/ans" onclick="document.querySelectorAll('.modal').forEach(x=>x.remove())">Open topic</a>` : ''}<a class="btn sm" href="#/glossary?q=${encodeURIComponent(g.t)}" onclick="document.querySelectorAll('.modal').forEach(x=>x.remove())">Glossary</a><button class="btn sm pri" data-act="closemodal">OK</button></div></div>`;
    document.body.appendChild(m);
  }
  function glossResults(q) {
    q = (q || '').trim().toLowerCase();
    const L = GL.filter(g => !q || g.t.toLowerCase().includes(q) || g.m.toLowerCase().includes(q)).sort((a, b) => a.t.localeCompare(b.t));
    let h = '', cur = '';
    L.slice(0, q ? 400 : 1000).forEach(g => { const L0 = g.t[0].toUpperCase(); if (!q && L0 !== cur) { cur = L0; h += `<div class="gl-letter">${esc(L0)}</div>`; } h += `<div class="gl-item"><b>${esc(g.t)}</b><span>${esc(g.m)}</span>${g.tid && T(g.tid) ? `<a class="tiny" href="#/topic/${g.tid}/ans">${subjChip(subjOf(g.tid))} ${esc(shortName(T(g.tid).name).slice(0, 40))} →</a>` : ''}</div>`; });
    return h || '<div class="card empty">No term found.</div>';
  }
  function vGlossary(q) {
    return `<div class="phead"><div class="pt"><div class="eyebrow">Glossary · ${GL.length} terms</div><h1>Big words, simple meanings</h1><p class="small">Every highlighted word inside an answer can be tapped for its meaning. Learn the definitions here – they are easy 2-mark answers.</p></div>${ILL('archive')}</div>
      <div class="card" style="position:sticky;top:64px;z-index:5"><input type="search" id="glsearch" value="${esc(q || '')}" placeholder="Search a term – e.g. AMTSL, sampling, IPHS" aria-label="Search glossary"></div><div class="card gl-list" id="glResults">${glossResults(q)}</div>`;
  }

  /* ---------- full-mark writing guide (top of the answer tab) */
  function fullMarkCard(id) {
    const a = A[id], f = FMK.fm[id]; if (!a) return '';
    const heads = a.sections.map(s => s.h);
    const d0 = (a.defs || [])[0];
    const five = a.sections.slice(0, 5).map(s => { const pts = s.subs.flatMap(b => b.items.filter(i => i.t === 'pt' && !i.l).map(i => i.x)).slice(0, 2); return `<li><b>${esc(s.h)}</b>${pts.length ? `<ul>${pts.map(p => `<li>${esc(p)}</li>`).join('')}</ul>` : ''}</li>`; }).join('');
    const two = (a.recall || []).slice(0, 3).map(r => `<li>${esc(r[1])}</li>`).join('');
    return `<div class="card fullmark"><div class="row between"><h2 style="margin:0">${ic('edit')} Write it for full marks</h2>${a.write ? '' : ''}</div>
      ${a.write ? `<div class="fm-split">${esc(a.write)}</div>` : ''}
      <ol class="fm-steps">${f ? `<li><span class="fm-k">Start with</span><span>${esc(f.i)}</span></li>` : ''}${d0 ? `<li><span class="fm-k">Definition</span><span>${/general/i.test(d0.by) ? '' : 'According to ' + esc(d0.by) + ', '}${esc(d0.x)}</span></li>` : ''}
      <li><span class="fm-k">Headings</span><span class="fm-heads">${heads.map((x, i) => `<a href="#/topic/${id}/ans/${i}">${esc(x)}</a>`).join('')}${FMK.xtra[id] ? '<a href="#xtra">Extra textbook points</a>' : ''}</span></li>
      ${f && f.d ? `<li><span class="fm-k">Draw</span><span>${esc(f.d)}</span></li>` : ''}${f && f.k.length ? `<li><span class="fm-k">Underline</span><span class="fm-kw">${f.k.map(k => `<em>${esc(k)}</em>`).join('')}</span></li>` : ''}
      ${f ? `<li><span class="fm-k">End with</span><span>${esc(f.c)}</span></li>` : ''}</ol>
      <p class="tiny muted" style="margin:8px 0 0">Examiners give full marks for: correct definition with author · neat headings · enough points under each heading · a labelled diagram/table · a 2-line conclusion. Tap any <span class="term" style="pointer-events:none">highlighted word</span> for its meaning.</p></div>`;
  }
  function xtraHtml(id) {
    const X1 = FMK.xtra[id]; if (!X1) return '';
    return `<div class="ans-sec xtra" id="xtra"><div class="h"><span class="n">+</span><h3>Extra textbook points – add these to score more</h3></div><div class="ans-body">${X1.map(b => `<div class="subh">${esc(b.h)}</div><ul class="pts">${b.p.map(p => `<li>${esc(p)}</li>`).join('')}</ul>`).join('')}<p class="tiny muted">Written in our own words from the CBS Community Health Nursing II textbook and standard guidelines.</p></div></div>`;
  }
  function conclHtml(id) { const f = FMK.fm[id]; return f ? `<div class="concl"><b>Conclusion:</b> ${esc(f.c)}</div>` : ''; }
  function introHtml(id) { const f = FMK.fm[id]; return f ? `<div class="intro"><b>Introduction:</b> ${esc(f.i)}</div>` : ''; }

  /* ================================================================== v7 · SIX-PHASE EXAM ANSWERS · BENTO HOME · APP CHROME */
  const TBREF = (() => {
    const K = 'Sandeep Kaur (CBS) Midwifery', MY = 'Myles 17e', CB = 'CBS Nursing Research & Statistics', SU = 'Suresh Sharma NR', CH = 'CBS Community Health Nursing II';
    const m = {};
    const put = (ids, ref) => ids.forEach(i => { (m[i] = m[i] || []).push(ref); });
    put(['OBG-45'], K + ' · Unit 1'); put(['OBG-46', 'OBG-47', 'OBG-48', 'OBG-49', 'OBG-60'], K + ' · Unit 2'); put(['OBG-50', 'OBG-51', 'OBG-52'], K + ' · Unit 3');
    put(['OBG-53', 'OBG-54', 'OBG-55', 'OBG-21'], K + ' · Unit 4'); put(['OBG-56', 'OBG-57'], K + ' · Unit 5'); put(['OBG-58'], K + ' · Unit 6');
    put(['OBG-0', 'OBG-1', 'OBG-2', 'OBG-3', 'OBG-4', 'OBG-5', 'OBG-6', 'OBG-7', 'OBG-8', 'OBG-9', 'OBG-10', 'OBG-11', 'OBG-12', 'OBG-13', 'OBG-14'], K + ' · Unit 7');
    put(['OBG-15', 'OBG-16', 'OBG-17', 'OBG-18', 'OBG-19', 'OBG-20', 'OBG-22', 'OBG-23'], K + ' · Unit 8'); put(['OBG-25', 'OBG-26', 'OBG-27', 'OBG-28'], K + ' · Unit 9');
    put(['OBG-29', 'OBG-30', 'OBG-31', 'OBG-32', 'OBG-33', 'OBG-34', 'OBG-35'], K + ' · Unit 10'); put(['OBG-24'], K + ' · Unit 11'); put(['OBG-59'], K + ' · Unit 12');
    put(['OBG-46'], MY + ' · Ch 3'); put(['OBG-48', 'OBG-49'], MY + ' · Ch 5'); put(['OBG-49', 'OBG-60'], MY + ' · Ch 6'); put(['OBG-47', 'OBG-49'], MY + ' · Ch 7'); put(['OBG-51'], MY + ' · Ch 10');
    put(['OBG-50', 'OBG-52'], MY + ' · Ch 11'); put(['OBG-14'], MY + ' · Ch 13'); put(['OBG-0', 'OBG-1', 'OBG-2', 'OBG-3'], MY + ' · Ch 14'); put(['OBG-5', 'OBG-6', 'OBG-7', 'OBG-8'], MY + ' · Ch 15');
    put(['OBG-11'], MY + ' · Ch 16'); put(['OBG-21'], MY + ' · Ch 17'); put(['OBG-53'], MY + ' · Ch 19'); put(['OBG-54'], MY + ' · Ch 20'); put(['OBG-55', 'OBG-19'], MY + ' · Ch 21');
    put(['OBG-13', 'OBG-18', 'OBG-23'], MY + ' · Ch 22'); put(['OBG-16'], MY + ' · Ch 23'); put(['OBG-22'], MY + ' · Ch 24'); put(['OBG-20', 'OBG-19'], MY + ' · Ch 25'); put(['OBG-57'], MY + ' · Ch 27');
    put(['OBG-56'], MY + ' · Ch 28'); put(['OBG-25', 'OBG-26', 'OBG-27'], MY + ' · Ch 29'); put(['OBG-28'], MY + ' · Ch 30'); put(['OBG-58'], MY + ' · Ch 32'); put(['OBG-30'], MY + ' · Ch 33');
    put(['OBG-29'], MY + ' · Ch 34'); put(['OBG-33', 'OBG-34'], MY + ' · Ch 35'); put(['OBG-34'], MY + ' · Ch 36'); put(['OBG-31', 'OBG-32', 'OBG-33'], MY + ' · Ch 37');
    [['NR-3', 1], ['NR-2', 1], ['NR-1', 2], ['NR-25', 2], ['NR-15', 3], ['NR-6', 4], ['NR-4', 5], ['NR-5', 5], ['NR-7', 6], ['NR-8', 8], ['NR-9', 8], ['NR-10', 8], ['NR-11', 8], ['NR-12', 9], ['NR-13', 10], ['NR-16', 10], ['NR-14', 11], ['NR-17', 12], ['NR-23', 13], ['NR-24', 13], ['NR-0', 13], ['NR-22', 14], ['NR-21', 14], ['NR-20', 15], ['NR-18', 16], ['NR-19', 16], ['NR-19', 17]].forEach(([i, c]) => put([i], CB + ' · Ch ' + c));
    [['NR-3', '01'], ['NR-2', '01'], ['NR-1', '02'], ['NR-25', '02'], ['NR-6', '03'], ['NR-4', '04'], ['NR-5', '04'], ['NR-7', '05'], ['NR-11', '07'], ['NR-8', '07'], ['NR-9', '07'], ['NR-10', '07'], ['NR-12', '08'], ['NR-13', '09'], ['NR-14', '09'], ['NR-16', '09'], ['NR-17', '10'], ['NR-23', '11'], ['NR-24', '11'], ['NR-0', '11'], ['NR-20', '12'], ['NR-21', '12'], ['NR-22', '12'], ['NR-18', '13'], ['NR-19', '14']].forEach(([i, c]) => put([i], SU + ' · Ch ' + c));
    [[12, [0, 1, 2, 3, 4, 5, 6]], [13, [7, 8, 9, 10, 11, 12, 13]], [14, [14, 15, 16, 17, 18]], [15, [19, 20, 21, 22, 23, 24]], [16, [25, 26]], [17, [27]], [18, [28]], [19, [29, 38]], [20, [30, 31, 32, 33, 34, 35, 37]], [21, [36]], [22, [39]], [23, [40]], [24, [41, 42]]].forEach(([c, ids]) => put(ids.map(i => 'CHN-' + i), CH + ' · Ch ' + c));
    return m;
  })();
  const trunc = (x, n) => { x = String(x).replace(/\s+/g, ' ').trim(); return x.length > n ? x.slice(0, n - 1).replace(/\s\S*$/, '') + '…' : x; };
  const short1 = (x, n) => { x = String(x).replace(/\s+/g, ' ').trim(); const c = x.split(/\s[–—-]\s|:\s|;\s/)[0]; const s = c.length >= 12 ? c : x; return s.length > (n || 90) ? s.slice(0, (n || 90) - 1).replace(/\s\S*$/, '') + '…' : s; };
  const ptsOf = (sec, n) => sec.subs.flatMap(b => b.items.filter(i => i.t === 'pt' && !i.l).map(i => i.x)).slice(0, n);
  const starRate = n => { const k = n >= 12 ? 5 : n >= 7 ? 4 : n >= 4 ? 3 : n >= 2 ? 2 : 1; return { k, s: '★'.repeat(k) + '☆'.repeat(5 - k), l: ['Rarely asked', 'Occasionally asked', 'Often asked', 'Frequently asked', 'Very frequently asked'][k - 1] }; };
  const MKS = [['ESSAY', '15 marks', 'Essay'], ['SN', '5 marks', 'Short note'], ['SA', '2 marks', 'Short answer'], ['MCQ', '1 mark', 'MCQ']];

  /* Phase 1 – question identification */
  function phaseQuestions(id) {
    const t = T(id), s = subjOf(id), r = starRate(t.n), tier = TIER[id];
    let h = `<div class="ph-card"><div class="ph-k">${ic('target')} Question identification</div>
      <div class="qid-grid"><div><span>Subject</span><b>${esc(SUBJ_NAME[s] || SHORT[s])}</b></div><div><span>Unit</span><b>${esc(t.unit)}</b></div><div><span>Asked</span><b>${t.n}×</b></div><div><span>DRMGR</span><b>${t.dr}×</b></div></div>
      <div class="freq"><span class="stars-l">${r.s}</span><b>${r.l}</b>${tier ? `<span class="chip ${tier === 'vh' ? 'hot' : 'br'}">${tier === 'vh' ? 'Very high priority' : tier === 'h' ? 'High priority' : 'Moderate'}</span>` : ''}</div></div>`;
    MKS.forEach(([c, m, l]) => {
      const qs = (t.q[c] || []).slice().sort((a, b) => (b.c || 1) - (a.c || 1)); if (!qs.length) return;
      h += `<div class="ph-card"><div class="row between"><div class="ph-k">${ic('file')} ${m} · ${l}</div><span class="cnt">${qs.length}</span></div><ol class="exactq">${qs.map((q, i) => `<li class="${i >= 6 ? 'more' : ''} ${q.d ? 'dr' : ''}"><span class="eq">“${esc(q.t)}”</span><span class="eqm">${(q.c || 1) > 1 ? `<b>×${q.c}</b> ` : ''}${srcLinks(id, q.s, 6)}</span></li>`).join('')}</ol>${qs.length > 6 ? `<button class="btn sm ghost" data-act="showmore">${ic('chevd')} Show all ${qs.length}</button>` : ''}</div>`;
    });
    const tq = (M.tq || []).filter(q => (q.tids || []).includes(id));
    if (tq.length) h += `<div class="ph-card"><div class="ph-k">${ic('list')} Teacher's model-exam questions</div><ol class="exactq">${tq.map(q => `<li><span class="eq">“${esc(q.q)}”</span><span class="eqm">${q.cat === 'LA' ? '15 marks' : q.cat === 'SA' ? '5 marks' : '2 marks'} · teacher's list</span></li>`).join('')}</ol></div>`;
    h += `<p class="tiny muted">Yellow = DRMGR-ERI paper. ×N = number of papers that asked it.</p>`;
    return h;
  }
  /* Phase 2 – quick revision flow */
  function phaseQuick(id) {
    const a = A[id], f = FMK.fm[id], d0 = (a.defs || [])[0];
    let h = `<div class="ph-card"><div class="ph-k">${ic('bolt')} Quick revision · 2-minute read</div><div class="flowq"><div class="fq main"><span>Main concept</span><b>${esc(shortName(T(id).name))}</b></div>`;
    if (d0) h += `<div class="fq-ar">↓</div><div class="fq"><span>Definition</span>${esc(short1(d0.x, 220))}</div>`;
    a.sections.slice(0, 8).forEach(sc => { const p = ptsOf(sc, 3).map(x => short1(x, 70)); h += `<div class="fq-ar">↓</div><div class="fq"><span>${esc(sc.h)}</span>${p.length ? `<ul>${p.map(x => `<li>${esc(x)}</li>`).join('')}</ul>` : ''}</div>`; });
    if (f) h += `<div class="fq-ar">↓</div><div class="fq out"><span>Outcome</span>${esc(f.c)}</div>`;
    h += `</div></div>`;
    if (a.mnemonic) h += `<div class="mnemo"><div class="tiny muted" style="font-weight:800">MEMORY TRICK</div><div class="w">${esc(a.mnemonic.title)}</div><p>${esc(a.mnemonic.x)}</p></div>`;
    if ((a.recall || []).length) h += `<div class="ph-card"><div class="row between"><div class="ph-k">${ic('cards')} Recall – answer in your head, then tap</div><a class="btn sm" href="#/flash/t:${id}">${ic('cards')} Flashcards</a></div>${a.recall.slice(0, 10).map(r => `<details class="rc"><summary>${esc(r[0])}</summary><p>${esc(r[1])}</p></details>`).join('')}</div>`;
    return h;
  }
  /* Phase 3 – memory outline + mind map */
  const ROMAN = ['I', 'II', 'III', 'IV', 'V', 'VI', 'VII', 'VIII', 'IX', 'X', 'XI', 'XII', 'XIII', 'XIV', 'XV'];
  function phaseOutline(id) {
    const a = A[id];
    let h = `<div class="ph-card"><div class="ph-k">${ic('list')} Complete memory outline – write these headings first</div><div class="mol">`;
    a.sections.forEach((sc, i) => {
      h += `<div class="mol-1"><b>${ROMAN[i] || i + 1}. ${esc(sc.h)}</b>`;
      sc.subs.forEach(b => {
        const its = b.items.filter(x => x.t === 'pt' && !x.l).slice(0, 6).map(x => short1(x.x, 60));
        if (b.h) h += `<div class="mol-2">• ${esc(b.h)}${its.length ? `<div class="mol-3">${its.map(x => `<div>○ ${esc(x)}</div>`).join('')}</div>` : ''}</div>`;
        else its.forEach(x => { h += `<div class="mol-2">• ${esc(x)}</div>`; });
      });
      h += `</div>`;
    });
    h += `</div></div><div class="ph-card"><div class="ph-k">${ic('map')} Mind map</div>${mindmap(id)}</div>` + dgCard(id);
    return h;
  }
  /* Phase 4 – exam pearls */
  function phasePearls(id) {
    const a = A[id], f = FMK.fm[id];
    let h = '';
    if ((a.defs || []).length) h += `<div class="ph-card"><div class="ph-k">${ic('book')} Definitions – learn word for word</div>${a.defs.map(d => `<div class="pearl def"><b>${/general/i.test(d.by) ? 'Definition' : esc(d.by)}</b><span>${esc(d.x)}</span></div>`).join('')}</div>`;
    const nums = []; a.sections.forEach(sc => sc.subs.forEach(b => b.items.forEach(i => { if (i.t === 'pt' && /\d/.test(i.x) && i.x.length < 200 && nums.length < 14) nums.push([sc.h, i.x]); })));
    if (nums.length) h += `<div class="ph-card"><div class="ph-k">${ic('star')} Exam pearls – numbers & facts examiners look for</div>${nums.map(([hh, x]) => `<div class="pearl"><span class="pk">★</span><span>${esc(x)}<em>${esc(hh)}</em></span></div>`).join('')}</div>`;
    if (a.tip) h += `<div class="ph-card tipc"><div class="ph-k">${ic('bulb')} Examiner's tip</div><p>${esc(a.tip)}</p></div>`;
    if (f && f.k.length) h += `<div class="ph-card"><div class="ph-k">${ic('edit')} Underline these key words</div><div class="fm-kw">${f.k.map(k => `<em>${esc(k)}</em>`).join('')}</div></div>`;
    if (FMK.xtra[id]) h += `<div class="ph-card">${xtraHtml(id).replace('id="xtra"', '')}</div>`;
    h += chapterCard(id);
    return h || '<div class="card empty">No pearls yet.</div>';
  }
  /* Phase 5 – complete exam answer with 15 / 5 / 2-mark versions */
  /* ---------- textbook chapters & year-paper links (v7.5) */
  const chapterList = id => { const CH = window.CHAPTERS || {}; const out = []; (TBREF[id] || []).forEach(r => { const c = CH[r]; if (c) { out.push(c); if (/Suresh Sharma NR · Ch 07$/.test(r) && CH['Suresh Sharma NR · Ch 07B']) out.push(CH['Suresh Sharma NR · Ch 07B']); } }); return out; };
  function chapterCard(id) {
    const L = chapterList(id); if (!L.length) return '';
    return `<div class="ph-card"><div class="ph-k">${ic('book')} Textbook chapters for this topic</div>${L.map(c => `<div class="chap"><span class="chap-t"><b>${esc(c[1])}</b><span>${esc(c[2])}</span></span><button class="btn sm pri" data-act="preview" data-id="${esc(c[0])}" data-title="${esc(c[1] + ' – ' + c[2])}">${ic('eye')} Read</button><a class="btn sm" href="https://drive.google.com/file/d/${esc(c[0])}/view" target="_blank" rel="noopener" aria-label="Open in Drive">${ic('ext')}</a></div>`).join('')}<p class="tiny muted" style="margin:6px 0 0">Opens your chapter PDF from Google Drive inside the app.</p></div>`;
  }
  const PAPER = (() => { const m = {}; AR.forEach((p, i) => { const base = [p.tag, p.m, p.y].filter(Boolean).join(' '); [base + (p.t && p.t !== 'University' ? ' ' + p.t : ''), base, [p.u, p.m, p.y].filter(Boolean).join(' '), p.tag].forEach(k => { const key = p.s + '|' + k; if (!(key in m)) m[key] = i; }); }); return m; })();
  const paperHref = (s, label) => { const i = PAPER[s + '|' + label]; return i == null ? '' : `#/archive/${s}/${i}`; };
  const srcLinks = (tid, arr, n) => { const s = subjOf(tid); const a = (arr || []).slice(0, n || 99); return a.map(x => { const h = paperHref(s, x); return h ? `<a class="srcl" href="${h}" title="Open this year's paper">${esc(x)}</a>` : `<span class="srcl off">${esc(x)}</span>`; }).join(' ') + ((arr || []).length > a.length ? ` <span class="srcl off">+${arr.length - a.length}</span>` : ''); };
  const dgFig = k => window.DIAGRAMS && DIAGRAMS[k] ? `<figure class="dgm"><div style="max-width:720px;margin:0 auto">${DIAGRAMS[k].svg}</div><figcaption class="cap">${esc(DIAGRAMS[k].cap)}</figcaption></figure>` : '';
  const dgKeys = id => (window.DGMAP && DGMAP[id] || []).filter(k => window.DIAGRAMS && DIAGRAMS[k]);
  const dgCard = (id, n) => { const ks = dgKeys(id).slice(0, n || 9); return ks.length ? `<div class="ph-card"><div class="ph-k">${ic('map')} Diagram to draw${ks.length > 1 ? 's' : ''}</div>${ks.map(dgFig).join('')}<p class="tiny muted">Draw it neatly in pencil, label every part and give it a title – examiners give separate marks for it.</p></div>` : ''; };
  const bookCard7 = id => { const b = window.BOOKS && BOOKS.t[id]; return b ? `<a class="card row book7" href="https://docs.google.com/document/d/${b[1]}/edit" target="_blank" rel="noopener"><span class="ti b">${ic('file')}</span><span style="flex:1;min-width:0"><b>Printable answer book · ${esc(b[0])}</b><br><span class="tiny muted">Google Doc in your Drive – same six steps, ready to print</span></span>${ic('ext')}</a>` : ''; };
  function vFacts(q, g) {
    const F = window.CHNFACTS; if (!F) return '<div class="card empty">Facts not loaded.</div>';
    q = (q || '').trim().toLowerCase(); g = g || 'all';
    let h = `<div class="card"><h1>${ic('bulb')} CHN quick facts</h1><p class="small muted">Years, full forms, committees, acts, agencies and health days that examiners ask as 2-mark and MCQ questions. ${esc(F.src)}</p><input class="inp" id="factq" type="search" placeholder="Search e.g. 1952, Bhore, ICDS, 11 July" value="${esc(q)}" data-fq="1" aria-label="Search facts"><div class="chips" style="margin-top:8px">${[['all', 'All']].concat(F.groups.map(x => [x.k, x.t])).map(([k, l]) => `<button class="chip ${k === g ? 'on' : ''}" data-go="#/facts/${k}${q ? '?q=' + encodeURIComponent(q) : ''}">${esc(l)}</button>`).join('')}</div></div>`;
    return h + `<div id="factBody" data-g="${esc(g)}">${factsBody(q, g)}</div>`;
  }
  function factsBody(q, g) {
    const F = window.CHNFACTS; q = (q || '').trim().toLowerCase(); let h = '';
    F.groups.filter(x => g === 'all' || x.k === g).forEach(x => {
      const rows = x.rows.filter(r => !q || r.join(' ').toLowerCase().includes(q)); if (!rows.length) return;
      h += `<div class="card"><h3>${esc(x.t)} <span class="cnt">${rows.length}</span></h3><div class="ftbl">${rows.map(r => `<div class="frow"><b>${esc(r[0])}</b><span>${esc(r[1])}</span>${r[2] ? `<em>${esc(r[2])}</em>` : ''}</div>`).join('')}</div></div>`;
    });
    return h || '<div class="card empty">No fact matches.</div>';
  }
  function vDiagrams() {
    const ks = Object.keys(window.DIAGRAMS || {}); const by = {};
    const owner = {}; Object.entries(window.DGMAP || {}).forEach(([t, l]) => l.forEach(k => { if (!owner[k]) owner[k] = t; }));
    Object.entries(A).forEach(([t, a]) => JSON.stringify(a).replace(/"k":"(\w+)"/g, (m, k) => { if (!owner[k]) owner[k] = t; return m; }));
    ks.forEach(k => { const t = owner[k]; const s = t ? subjOf(t) : 'Other'; (by[s] = by[s] || []).push(k); });
    let h = `<div class="card"><h1>${ic('map')} Diagrams</h1><p class="small muted">${ks.length} labelled diagrams. Tap any diagram to enlarge it; tap its topic to read the answer.</p></div>`;
    ['OBG', 'CHN', 'NR', 'Other'].forEach(s => { if (!by[s]) return; h += `<div class="s-${s}"><h2 class="sec-h">${s === 'Other' ? 'Other' : subjChip(s)} <span class="cnt">${by[s].length}</span></h2>` + by[s].map(k => { const t = owner[k] && T(owner[k]); return `<div class="card">${dgFig(k)}${t ? `<a class="tiny" href="#/topic/${owner[k]}/ans">${esc(shortName(t.name))} →</a>` : ''}</div>`; }).join('') + '</div>'; });
    return h;
  }
  function phaseAnswer(id) {
    const a = A[id], f = FMK.fm[id], mk = S.mk || '15', d0 = (a.defs || [])[0];
    let h = `<div class="mk-seg" role="tablist">${[['15', '15 marks', 'Essay'], ['5', '5 marks', 'Short note'], ['2', '2 marks', 'Short answer']].map(([k, l, sub]) => `<button role="tab" aria-selected="${mk === k}" data-act="mk" data-k="${k}"><b>${l}</b><span>${sub}</span></button>`).join('')}</div>`;
    if (mk === '2') {
      h += `<div class="ph-card ans2"><div class="ph-k">${ic('edit')} 2-mark answer · ½ page</div>${d0 ? `<p><b>Definition:</b> ${esc(d0.x)}</p>` : ''}<ul>${(a.recall || []).slice(0, 3).map(r => `<li>${esc(r[1])}</li>`).join('') || a.sections.slice(0, 3).map(sc => `<li><b>${esc(sc.h)}</b> – ${esc(short1((ptsOf(sc, 1)[0] || ''), 80))}</li>`).join('')}</ul><p class="tiny muted">Write the definition + 3–4 points. No introduction needed.</p></div>`;
    } else if (mk === '5') {
      h += `<div class="ph-card ans5"><div class="ph-k">${ic('edit')} 5-mark answer · 1–1½ pages</div>${d0 ? `<p><b>Definition:</b> ${esc(d0.x)}</p>` : ''}${a.sections.slice(0, 5).map((sc, i) => `<div class="a5"><b>${i + 1}. ${esc(sc.h)}</b><ul>${ptsOf(sc, 3).map(x => `<li>${esc(x)}</li>`).join('')}</ul></div>`).join('')}${f ? `<p><b>Draw:</b> ${esc(f.d)}</p><p><b>Conclusion:</b> ${esc(f.c)}</p>` : ''}<p class="tiny muted">Definition + 4–5 headings with 2–3 points each + one small diagram or table.</p></div>` + dgCard(id, 1);
    } else {
      h += fullMarkCard(id) + dgCard(id) + `<div class="card">${answerHtml(id)}</div>`;
    }
    return h;
  }
  const SUBJ_NAME = { CHN: 'Community Health Nursing II', NR: 'Nursing Research & Statistics', OBG: 'Midwifery / OBG Nursing I & II' };
  function vTopic7(id, tab) {
    const t = T(id); if (!t) return `<div class="card empty">Topic not found. <a href="#/syllabus/OBG">Study</a></div>`;
    const s = subjOf(id), a = A[id], st = S.topics[id] || {}, nd = nextDue(id), r = starRate(t.n);
    tab = { map: 'outline', mem: 'quick' }[tab] || tab || (a ? 'ans' : 'pyq');
    let h = `<div class="s-${s}"><section class="t7"><div class="row" style="gap:6px">${subjChip(s)}<span class="chip">${esc(t.unit.replace(/^(OBG I+|CHN|NR)?\s*(Unit\s*[IVX]+)?\s*[–:-]?\s*/i, '').slice(0, 42) || t.unit)}</span></div><h1>${esc(t.name)}</h1>
      <div class="t7-meta"><span class="stars-l">${r.s}</span><span>Asked ${t.n}×</span>${t.dr ? `<span class="chip dr">DRMGR ${t.dr}×</span>` : ''}${TIER[id] === 'vh' ? '<span class="chip hot">Very high</span>' : TIER[id] === 'h' ? '<span class="chip br">High</span>' : ''}</div>
      <div class="t7-acts">${st.learned ? `<button class="act-b on" data-act="unlearn" data-id="${id}">${ic('check')}<span>Learned</span></button>` : `<button class="act-b" data-act="learn" data-id="${id}">${ic('check')}<span>Mark learned</span></button>`}<button class="act-b" data-act="rev" data-id="${id}">${ic('repeat')}<span>Revised ${(st.rev || []).length}/3</span></button><button class="act-b" data-act="ft-task" data-min="50" data-label="${esc('Learn: ' + shortName(t.name))}" data-go2="">${ic('play')}<span>50-min focus</span></button><a class="act-b" href="#/mcq/${s}/${T2Ui(id)}/mix">${ic('quiz')}<span>MCQs</span></a></div>
      ${nd ? `<div class="tiny muted" style="margin-top:6px">Next revision ${fmt(nd)}</div>` : ''}</section>
      <div class="tabs7" role="tablist">${[['ans', 'Answer', 'book'], ['quick', 'Quick', 'bolt'], ['outline', 'Outline', 'list'], ['pearls', 'Pearls', 'star'], ['pyq', 'Questions', 'file'], ['quiz', 'Quiz', 'quiz']].map(([k, l, icn]) => `<button role="tab" aria-selected="${tab === k}" data-go="#/topic/${id}/${k}">${ic(icn)}<span>${l}</span></button>`).join('')}</div>`;
    if (!a && tab !== 'pyq') h += `<div class="notice">${ic('clock')} Answer coming in the next update – study the questions meanwhile.</div>`;
    if (a && tab === 'ans') h += phaseAnswer(id);
    if (a && tab === 'quick') h += phaseQuick(id);
    if (a && tab === 'outline') h += phaseOutline(id);
    if (a && tab === 'pearls') h += phasePearls(id);
    if (tab === 'pyq') h += phaseQuestions(id);
    if (a && tab === 'quiz') h += a.mcq.length ? `<div class="card"><h3>${ic('quiz')} Topic quiz</h3>${mcqHtml(a.mcq.map(m => Object.assign({ tid: id }, m)), 'T' + id)}<button class="btn sm" data-act="quizreset" data-q="T${id}">${ic('reset')} Reset</button></div><a class="card row" href="#/mcq/${s}/${T2Ui(id)}/mix" style="color:var(--ink)">${ic('quiz')} <b>Chapter MCQ bank →</b></a>` : '<div class="card empty">No quiz yet.</div>';
    if (tab === 'ans' || tab === 'pyq') h += (tab === 'ans' ? chapterCard(id) : '') + bookCard7(id) + answerDocsCard(id) + booksCard(id);
    h += `<details class="card notes7"><summary>${ic('edit')} My notes${S.notes[id] ? ' ·  saved' : ''}</summary><textarea data-note="${id}" placeholder="Page numbers, extra points, your own mnemonics…" aria-label="My notes">${esc(S.notes[id] || '')}</textarea></details></div>`;
    return h;
  }
  const T2Ui = id => { const s = subjOf(id); const i = C.subjects[s].units.findIndex(u => u.topics.includes(id)); return i < 0 ? 'all' : i; };

  /* ---------- page titles & back button (app chrome) */
  const ROOTS = { home: 1, syllabus: 1, practice: 1, pyq: 1, sprint: 1 };
  const TITLES = { home: 'VII Sem Prep', syllabus: 'Study', topic: 'Answer', inc: 'INC syllabus', glossary: 'Glossary', diagrams: 'Diagrams', facts: 'CHN facts', downloads: 'PDF downloads', profile: 'My profile', syncsetup: 'Sync setup', print: 'Print', practice: 'Practice', mcq: 'MCQ practice', papers: 'Model papers', paper: 'Model paper', mocks: 'Mock papers', mock: 'Mock paper', model: "Teacher's questions", pyq: 'PYQ bank', predict: 'Predicted paper', archive: 'Year-wise papers', sprint: 'Plan', focus: 'Focus timer', level: "Today's level", flash: 'Flashcards', quiz: 'Quiz', revise: 'Revision', search: 'Search', settings: 'Settings', methods: 'How it works' };
  function chromeTitle(p0) {
    const tEl = document.querySelector('.logo .txt b'), sEl = document.querySelector('.logo .txt span'), mark = document.querySelector('.logo .mark');
    if (!tEl) return;
    const root = !p0 || !!ROOTS[p0];
    tEl.textContent = TITLES[p0] || 'VII Sem Prep';
    if (sEl) sEl.textContent = p0 === 'home' || !p0 ? 'CHN II · NR&S · OBG' : '';
    document.querySelector('.logo').classList.toggle('back', !root);
    if (mark) mark.innerHTML = root ? '<svg class="ic" viewBox="0 0 24 24" aria-hidden="true"><path d="M3 12h4l3-8 4 16 3-8h4"/></svg>' : ic('arrowl');
    document.querySelector('.logo').setAttribute('aria-label', root ? 'Home' : 'Back');
  }
  document.addEventListener('click', e => {
    const lg = e.target.closest('.logo.back'); if (!lg) return;
    e.preventDefault(); e.stopPropagation();
    if (history.length > 1) history.back(); else location.hash = '#/home';
  }, true);

  /* ---------- bento HOME */
  const AVOID_SHORT = ['Phone in another room', 'No reels between blocks', 'Recall, don\'t re-read', 'Skip "moderate" topics till ★★★ done', 'No studying in bed', 'Mute group chats', 'Never skip diagram + conclusion', 'No all-nighters', 'Don\'t rewrite notes – test yourself', 'Don\'t compare with friends'];
  function vHome() {
    const o = overall(), p = pace(), ne = nextExam(), hr = new Date().getHours(), hi = (hr < 12 ? 'Good morning' : hr < 17 ? 'Good afternoon' : 'Good evening') + (curProf() ? ', ' + curProf().name.split(' ')[0] : '');
    const f = focusToday(), goalM = p.goal * 60, fp = Math.min(100, Math.round(f / goalM * 100)), ms = mstatToday(), tasks = coachTasks(), first = tasks[0];
    const run = ftRunning(), c = ne ? cd(ne) : null;
    let h = `<div class="bento">`;
    h += `<section class="bt w2 hero7"><div class="h7-l"><div class="hi">${hi}</div>${ne ? `<div class="h7-cd"><b class="cd" data-cd="${ne.date}T${ne.t}">${esc(cdText(ne))}</b><span>to ${esc(ne.label)}</span></div><div class="h7-sub">${ic('clock')} ${fmt(ne.date, { weekday: 'short', day: 'numeric', month: 'short' })} · ${ne.kind === 'model' ? '1–3 PM' : '10 AM'}</div>` : '<div class="h7-cd"><b>Done 🎓</b></div>'}</div>
      <div class="ring sm">${ringSvg(o.pct, 88, 9)}<div class="val"><div><b>${o.pct}%</b><br><span>ready</span></div></div></div></section>`;
    h += `<a class="bt goal7" href="#/focus"><div class="bt-k">${ic('clock')} Today</div><div class="g7"><b>${hm(f)}</b><span>of ${p.goal} h</span></div><div class="bar"><i style="width:${fp}%"></i></div></a>`;
    h += `<div class="bt stat7"><div class="bt-k">${ic('flame')} Streak</div><div class="g7"><b>${streak()}</b><span>days</span></div><div class="tiny muted">${ms.n} MCQs today · ${learnedToday()} learned</div></div>`;
    if (run) { const ft = FT(); h += `<a class="bt w2 live7" href="#/focus"><span class="dot"></span><b data-ft>--:--</b><span>${esc(ft.mode === 'focus' ? short1(ft.label, 40) : 'Break')}</span>${ic('arrowr')}</a>`; }
    if (first) h += `<section class="bt w2 now7"><div class="bt-k">${ic('play')} Start now</div><h2>${esc(trunc(first.t, 80))}</h2><div class="row" style="gap:8px;margin-top:10px"><button class="btn pri" data-act="ft-task" data-min="${first.min}" data-label="${esc(first.t)}" data-go2="${esc(first.go)}">${ic('play')} ${first.min} min</button><a class="btn" href="${first.go}">${ic('book')} Open</a></div></section>`;
    h += `<section class="bt w2"><div class="row between"><div class="bt-k">${ic('list')} Up next</div><button class="iconbtn sm" data-act="why-goal" aria-label="Why this target">${ic('info')}</button></div><ul class="next7">${tasks.slice(1, 5).map(t => `<li><a href="${t.go}"><span class="n7i ${t.k}">${ic({ rev: 'repeat', learn: 'book', mcq: 'quiz', tq: 'file', paper: 'edit' }[t.k] || 'dot')}</span><span class="n7t">${esc(trunc(t.t, 70))}</span><span class="n7m">${t.min}m</span></a></li>`).join('')}</ul></section>`;
    const APPS = [['#/level/' + ((C.plan[currentLevel()] || {}).date || ''), 'map', 'Today', 'v'], ['#/focus', 'clock', 'Timer', 'o'], ['#/mcq', 'quiz', 'MCQs', 'g'], ['#/papers', 'edit', 'Model papers', 'p'],
      ['#/syllabus/' + ((ne && ne.s) || 'CHN'), 'book', 'Answers', 'b'], ['#/predict/' + ((ne && ne.s) || 'CHN'), 'target', 'Predicted', 'v'], ['#/pyq/' + ((ne && ne.s) || 'CHN') + '/ESSAY', 'file', 'PYQ bank', 'b'], ['#/model/' + ((ne && ne.s) || 'CHN'), 'list', "Teacher's Qs", 't'],
      ['#/flash/due', 'cards', 'Flashcards', 'p'], ['#/revise', 'repeat', 'Revision', 'g'], ['#/mocks', 'clock', 'Mocks', 'o'], ['#/archive/' + ((ne && ne.s) || 'CHN'), 'archive', 'Year papers', 't'],
      ['#/inc/' + ((ne && ne.s) || 'CHN'), 'book', 'INC syllabus', 'g'], ['#/glossary', 'brain', 'Glossary', 'o'], ['#/sprint', 'bolt', 'Plan', 'v'], ['#/search', 'search', 'Search', 'b'],
      ['#/profile', 'star', 'My profile', 'v'], ['#/downloads', 'download', 'PDF notes', 'o'], ['#/facts', 'bulb', 'CHN facts', 'g'], ['#/mcq/' + ((ne && ne.s) || 'CHN') + '/all/pyq', 'quiz', 'PYQ MCQs', 'b'], ['#/diagrams', 'eye', 'Diagrams', 'p'], ['https://drive.google.com/drive/folders/' + ((window.BOOKS || {}).folder || ''), 'file', 'Drive books', 't', 1], ['https://docs.google.com/spreadsheets/d/' + ((window.BOOKS || {}).sheet || '') + '/edit', 'checksq', 'Tracker sheet', 'g', 1], ['#/settings', 'gear', 'Settings', 'o']];
    h += `<section class="bt w2 apps7"><div class="bt-k">${ic('grid')} Everything</div><div class="apps">${APPS.map(([g, i, l, c, ext]) => `<a class="app" href="${g}"${ext ? ' target="_blank" rel="noopener"' : ''}><span class="ti ${c}">${ic(i)}</span><span>${l}</span></a>`).join('')}</div></section>`;
    h += `<section class="bt w2"><div class="row between"><div class="bt-k">${ic('clock')} Exams</div><a class="tiny" href="#/sprint">Plan →</a></div><div class="ex7">${examList().map(e => `<div class="exc ${e.kind} ${e.date < today() ? 'done' : e.date === today() ? 'today' : ''}"><b>${parse(e.date).getDate()}</b><span>${esc(fmt(e.date, { month: 'short' }))}</span><i>${esc(e.short)}</i><em>${e.kind === 'model' ? 'Model' : 'Univ'}</em></div>`).join('')}</div></section>`;
    h += SUBJ.map(s => { const ids = coreTopics(s), l = ids.filter(learned).length, pc = ids.length ? Math.round(l / ids.length * 100) : 0; return `<a class="bt subj7 s-${s}" href="#/syllabus/${s}"><div class="row between"><b>${esc(SHORT[s])}</b><span class="mono">${pc}%</span></div><div class="bar"><i style="width:${pc}%;background:var(--c)"></i></div><span class="tiny muted">${l}/${ids.length} topics</span></a>`; }).join('');
    h += `<section class="bt avoid7"><div class="bt-k">${ic('eye')} Avoid</div><ul>${AVOID_SHORT.slice(new Date().getDate() % 7, new Date().getDate() % 7 + 3).map(x => `<li>${esc(x)}</li>`).join('')}</ul></section>`;
    h += `</div>`;
    h += myPlanCard();
    h += `<p class="center tiny muted" style="margin:14px 0 4px"><a href="#/settings">${ic('gear')} Settings & backup</a></p>`;
    if (!IN_APP && /Android/i.test(navigator.userAgent)) h += `<a class="card soft row" style="text-decoration:none;color:inherit;align-items:center" href="${APK}" rel="noopener">${ic('download')}<span style="flex:1"><b>Get the Android app</b><br><span class="small muted">Alarms · widgets · offline</span></span>${ic('arrowr')}</a>`;
    return h;
  }

  /* ------------------------------------------------------------------ PROFILE & CLOUD SYNC (v7.5) */
  const SYNC_DEFAULT = '';
  const syncUrl = () => (sget('vii-sync-url') || SYNC_DEFAULT || '').trim();
  const syncSt = () => { try { return JSON.parse(sget('vii-sync-st:' + PROF.cur) || '{}'); } catch (e) { return {}; } };
  const setSyncSt = o => sset('vii-sync-st:' + PROF.cur, JSON.stringify(Object.assign(syncSt(), o)));
  async function sha(t) {
    try { const b = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(t)); return [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join('').slice(0, 32); }
    catch (e) { let h = 0; for (const c of t) h = (h * 31 + c.charCodeAt(0)) | 0; return 'h' + (h >>> 0).toString(16) + t.length; }
  }
  const normName = x => String(x || '').trim().replace(/\s+/g, ' ');
  async function makeSid(name, roll, pin) { return sha('vii|' + normName(name).toLowerCase() + '|' + String(roll || '').trim().toLowerCase() + '|' + String(pin || '').trim()); }
  function syncSummary() {
    let o = { learned: 0, total: 0, pct: 0 }; try { o = overall(); } catch (e) { }
    const xp = Object.values(S.xp || {}).reduce((a, b) => a + (+b || 0), 0);
    const ms = Object.values(S.mstat || {}).reduce((a, d) => ({ n: a.n + (d.n || 0), ok: a.ok + (d.ok || 0) }), { n: 0, ok: 0 });
    const fo = Object.values(S.focus || {}).reduce((a, b) => a + (+b || 0), 0);
    let st = 0; try { st = streak(); } catch (e) { }
    return { learned: o.learned, total: o.total, pct: o.pct, xp, streak: st, mcq: ms.n, mcqPct: ms.n ? Math.round(ms.ok / ms.n * 100) : 0, focusH: Math.round(fo / 6) / 10, pyq: Object.keys(S.pyq || {}).length, last: today() };
  }
  async function syncCall(body) {
    const u = syncUrl(); if (!u) throw new Error('nourl');
    const r = await fetch(u, { method: 'POST', body: JSON.stringify(body), headers: { 'Content-Type': 'text/plain;charset=utf-8' }, redirect: 'follow' });
    const j = await r.json(); if (!j || !j.ok) throw new Error((j && j.err) || 'server');
    return j;
  }
  let syncT = null, syncing = false;
  function queueSync(ms) { const p = curProf(); if (!p || !p.sid || !syncUrl()) return; setSyncSt({ pending: 1 }); clearTimeout(syncT); syncT = setTimeout(syncNow, ms == null ? 6000 : ms); }
  async function syncNow(manual) {
    const p = curProf(); if (!p || !p.sid) { if (manual) toast('Set up your profile first'); return; }
    if (!syncUrl()) { if (manual) toast('Cloud sync link not added yet – see Profile → Sync setup'); return; }
    if (!navigator.onLine) { setSyncSt({ pending: 1 }); if (manual) toast('Offline – will sync when internet is back'); return; }
    if (syncing) return; syncing = true;
    try {
      const j = await syncCall({ a: 'save', sid: p.sid, name: p.name, roll: p.roll || '', u: S._u || Date.now(), sum: syncSummary(), data: JSON.stringify(S) });
      setSyncSt({ last: Date.now(), pending: 0, err: '' });
      if (manual) toast('Progress saved to the cloud ✓');
      if (j.newer && j.data) { setSyncSt({ pending: 1 }); adoptRemote(j); }
    } catch (e) { setSyncSt({ err: String(e.message || e), pending: 1 }); if (manual) toast('Sync failed – ' + (e.message === 'nourl' ? 'no sync link' : 'will retry')); }
    syncing = false; if (location.hash.startsWith('#/profile')) rerender();
  }
  const NOMERGE = { ft: 1, theme: 1, mk: 1, _u: 1 };
  function mergeState(a, b, preferB, top) {
    if (Array.isArray(a) && Array.isArray(b)) { const out = a.slice(), seen = new Set(a.map(x => JSON.stringify(x))); b.forEach(x => { const k = JSON.stringify(x); if (!seen.has(k)) { seen.add(k); out.push(x); } }); return out; }
    if (a && b && typeof a === 'object' && typeof b === 'object') { const o = Object.assign({}, a); for (const k in b) { if (top && NOMERGE[k]) continue; o[k] = k in a ? mergeState(a[k], b[k], preferB) : b[k]; } return o; }
    if (typeof a === 'number' && typeof b === 'number') return Math.max(a, b);
    if (typeof a === 'boolean' && typeof b === 'boolean') return a || b;
    if (a == null || a === '') return b; if (b == null || b === '') return a;
    return preferB ? b : a;
  }
  function adoptRemote(j) {
    try {
      const d = JSON.parse(j.data), before = JSON.stringify(S);
      S = Object.assign(blank(), mergeState(S, d, (j.u || 0) > (S._u || 0), true)); S._u = Math.max(S._u || 0, j.u || 0, Date.now());
      sset(KEY, JSON.stringify(S)); setSyncSt({ last: Date.now() });
      if (JSON.stringify(S) !== before) { toast('Progress from your other devices added'); rerender(); }
      queueSync(800);
    } catch (e) { }
  }
  async function pullRemote(silent) {
    const p = curProf(); if (!p || !p.sid || !syncUrl() || !navigator.onLine) return false;
    try {
      const j = await syncCall({ a: 'load', sid: p.sid });
      if (j.found && j.data) { adoptRemote(j); return true; }
      queueSync(1500);
      setSyncSt({ last: Date.now(), err: '' });
    } catch (e) { if (!silent) toast('Could not reach the cloud'); setSyncSt({ err: String(e.message || e) }); }
    return false;
  }
  window.addEventListener('online', () => { if (syncSt().pending) syncNow(); });
  document.addEventListener('visibilitychange', () => { if (document.visibilityState === 'hidden' && syncSt().pending) syncNow(); });
  /* first-run sign-in */
  function welcomeModal(addNew) {
    if (document.querySelector('.welcome')) return;
    const m = document.createElement('div'); m.className = 'modal welcome';
    m.innerHTML = `<form class="box" id="welcomeForm" style="text-align:left;max-width:440px" data-add="${addNew ? 1 : ''}"><div class="eyebrow">${addNew ? 'Add a student' : 'Welcome'}</div><h2 style="margin:.2rem 0 .4rem">${addNew ? 'New student on this phone' : 'Who is studying?'}</h2><p class="small muted" style="margin:0 0 12px">Your name keeps your progress separate from other students. Add a 4-digit PIN to back up to the cloud and open the same progress on another phone.</p>
      <label class="fl">Your name<input class="inp" name="name" required maxlength="40" autocomplete="name" placeholder="e.g. Romal Roy"></label>
      <label class="fl">Roll number (optional)<input class="inp" name="roll" maxlength="20" placeholder="e.g. 21BN045"></label>
      <label class="fl">4-digit PIN (for cloud backup)<input class="inp" name="pin" inputmode="numeric" pattern="[0-9]{4}" maxlength="4" placeholder="••••"></label>
      <div class="row" style="justify-content:flex-end;gap:8px;margin-top:10px">${addNew ? '<button type="button" class="btn" data-act="closemodal">Cancel</button>' : ''}<button class="btn pri" type="submit">${ic('check')} Start</button></div><p class="tiny muted" style="margin:10px 0 0">Same name + roll + PIN on a new phone brings back your progress. Your PIN is never stored – only a scrambled code.</p></form>`;
    document.body.appendChild(m); setTimeout(() => { const i = m.querySelector('input'); if (i) i.focus(); }, 50);
  }
  async function submitWelcome(f) {
    const fd = new FormData(f), name = normName(fd.get('name')), roll = String(fd.get('roll') || '').trim(), pin = String(fd.get('pin') || '').trim();
    if (!name) return; if (pin && !/^\d{4}$/.test(pin)) { toast('PIN must be 4 digits'); return; }
    const add = !!f.dataset.add, id = 'p' + Date.now().toString(36);
    const prof = { id, name, roll, sid: pin ? await makeSid(name, roll, pin) : '', created: today() };
    if (!add && !PROF.list.length) prof.legacy = true;
    PROF.list.push(prof); PROF.cur = id; saveProf();
    f.closest('.modal').remove();
    if (add) { location.hash = '#/home'; location.reload(); return; }
    toast('Hi ' + name.split(' ')[0] + '! Your progress is saved on this phone' + (prof.sid ? ' and backed up when online' : ''));
    if (prof.sid) { const got = await pullRemote(true); if (!got) queueSync(2000); }
    rerender();
  }
  function switchProfile(id) { if (!PROF.list.some(p => p.id === id)) return; PROF.cur = id; saveProf(); location.hash = '#/home'; location.reload(); }
  async function setPin(f) {
    const p = curProf(); const pin = String(new FormData(f).get('pin') || '').trim();
    if (!/^\d{4}$/.test(pin)) { toast('PIN must be 4 digits'); return; }
    p.sid = await makeSid(p.name, p.roll, pin); saveProf(); toast('Cloud backup turned on'); const got = await pullRemote(true); if (!got) queueSync(500); rerender();
  }
  const agoTxt = t => { if (!t) return 'never'; const m = Math.round((Date.now() - t) / 6e4); return m < 1 ? 'just now' : m < 60 ? m + ' min ago' : m < 1440 ? Math.round(m / 60) + ' h ago' : Math.round(m / 1440) + ' days ago'; };
  function vProfile() {
    const p = curProf(); if (!p) { setTimeout(() => welcomeModal(), 30); return '<div class="card empty">Add your name to start.</div>'; }
    const st = syncSt(), url = syncUrl(), sm = syncSummary();
    const stTxt = !p.sid ? 'Cloud backup off – add a PIN below' : !url ? 'Cloud link not added yet' : !navigator.onLine ? 'Offline – will sync when internet is back' : st.err ? 'Last try failed – retrying' : st.pending ? 'Saving…' : 'Synced ' + agoTxt(st.last);
    let h = `<section class="card prof"><div class="row" style="gap:14px;flex-wrap:nowrap"><span class="avatar">${esc(p.name.split(' ').map(w => w[0]).join('').slice(0, 2).toUpperCase())}</span><div style="min-width:0;flex:1"><h1 style="margin:0">${esc(p.name)}</h1><div class="small muted">${p.roll ? 'Roll ' + esc(p.roll) + ' · ' : ''}since ${esc(fmt(p.created || today()))}</div></div></div>
      <div class="sync-st ${p.sid && url && !st.err ? 'ok' : ''}">${ic(p.sid && url ? 'check' : 'info')} ${esc(stTxt)}</div>
      <div class="pgrid"><div><b>${sm.learned}/${sm.total}</b><span>topics learned</span></div><div><b>${sm.streak}</b><span>day streak</span></div><div><b>${sm.mcq}</b><span>MCQs · ${sm.mcqPct}%</span></div><div><b>${sm.focusH} h</b><span>focus time</span></div></div>
      <div class="row" style="margin-top:12px">${p.sid && url ? `<button class="btn pri" data-act="sync-now">${ic('repeat')} Sync now</button>` : ''}<button class="btn" data-act="export">${ic('download')} Export backup</button></div></section>`;
    if (!p.sid) h += `<form class="card" id="pinForm"><h3>${ic('lock')} Turn on cloud backup</h3><p class="small muted">Choose a 4-digit PIN. With your name${p.roll ? ', roll number' : ''} and PIN you can open your progress on any phone.</p><div class="row"><input class="inp" name="pin" inputmode="numeric" pattern="[0-9]{4}" maxlength="4" placeholder="4-digit PIN" style="max-width:10rem" required><button class="btn pri" type="submit">Save PIN</button></div></form>`;
    h += `<div class="card"><h3>${ic('list')} Students on this phone</h3>${PROF.list.map(x => `<div class="tcard"><span class="avatar sm">${esc(x.name[0].toUpperCase())}</span><span class="nm col"><b>${esc(x.name)}</b><span class="tiny muted">${x.roll ? esc(x.roll) + ' · ' : ''}${x.sid ? 'cloud backup on' : 'this phone only'}</span></span>${x.id === PROF.cur ? '<span class="chip ok">Using</span>' : `<button class="btn sm" data-act="prof-switch" data-id="${x.id}">Switch</button>`}</div>`).join('')}<button class="btn" style="margin-top:10px" data-act="prof-add">${ic('upload')} Add another student</button><p class="tiny muted">Each student sees only their own progress. Switching keeps everyone's data safe on this phone.</p></div>`;
    h += `<div class="card"><h3>${ic('gear')} Cloud sync link</h3><p class="small muted">Your class rep (or you) sets up the Google Sheet once and shares the link. Paste it here.</p><form id="syncUrlForm" class="row"><input class="inp" name="url" type="url" placeholder="https://script.google.com/macros/s/…/exec" value="${esc(sget('vii-sync-url') || '')}" style="flex:1;min-width:12rem"><button class="btn" type="submit">Save link</button></form><p class="tiny muted"><a href="#/syncsetup">How to set up the Google Sheet (one-time, 5 minutes) →</a></p></div>`;
    return h;
  }
  function loadScript() { fetch('sync/Code.txt').then(r => r.text()).then(t => { const el = document.getElementById('gsCode'); if (el) el.textContent = t; }).catch(() => { const el = document.getElementById('gsCode'); if (el) el.textContent = 'Could not load – open sync/Code.txt'; }); }
  function vSyncSetup() {
    return `<div class="card"><h1>${ic('gear')} One-time Google Sheet setup</h1><p class="small muted">Do this once (class rep or you). Every student's progress then saves to one Google Sheet you own, and each student can only load their own.</p>
      <ol class="steps7"><li>Open the <b>VII Sem Prep – Class progress</b> Google Sheet in your Drive (or make a blank sheet).</li><li>Click <b>Extensions → Apps Script</b>. Delete what is there and paste the script below. Click <b>Save</b>.</li><li>Click <b>Deploy → New deployment</b> → type <b>Web app</b>. Set <i>Execute as: Me</i> and <i>Who has access: Anyone</i>. Click <b>Deploy</b> and allow access.</li><li>Copy the <b>Web app URL</b> (ends with <code>/exec</code>).</li><li>Paste it in <a href="#/profile">My profile → Cloud sync link</a>. Share this link with classmates: <code>${esc(location.origin + location.pathname)}?sync=YOUR_URL</code> – opening it adds the link automatically.</li></ol>
      <div class="row"><button class="btn pri" data-act="copy-script">${ic('file')} Copy script</button><a class="btn" href="sync/Code.txt" target="_blank" rel="noopener">${ic('ext')} View script</a></div><pre class="code" id="gsCode">Loading…</pre></div>`;
  }

  /* ------------------------------------------------------------------ PRINT / PDF VIEWS (v7.5) */
  const PDFS = [
    { k: 'OBG', f: 'pdf/OBG-full-notes.pdf', t: 'OBG I & II – Full notes', d: 'Every topic: PYQs with years, full exam answers, tables, diagrams, extra textbook points' },
    { k: 'CHN', f: 'pdf/CHN-II-full-notes.pdf', t: 'CHN II – Full notes', d: 'Every topic with PYQs, full answers, tables, diagrams and quick facts' },
    { k: 'NR', f: 'pdf/NRS-full-notes.pdf', t: 'NR&S – Full notes', d: 'Every topic with PYQs, full answers, formulas, tables and diagrams' },
    { k: 'guide', f: 'pdf/Exam-guide.pdf', t: 'Full exam guide', d: 'Analysis, priority topics, predicted papers, model papers with answer keys, CHN facts, writing tips' },
    { k: 'plan', f: 'pdf/Study-plan.pdf', t: 'Study plan', d: 'Day-by-day plan to the exams with topics, slots and exam timetable' }
  ];
  const pqHtml = (q, n) => (q || []).slice(0, n).map(x => `<li>${esc(x.t)}${(x.c || 1) > 1 ? ` <b>(×${x.c})</b>` : ''}<span class="pyr"> – ${esc((x.s || []).slice(0, 6).join(', '))}</span></li>`).join('');
  function printTopic(id) {
    const t = T(id); if (!t) return '';
    const s = subjOf(id), tier = TIER[id];
    let h = `<article class="pt-topic"><div class="pt-head"><span class="pt-subj">${esc(SHORT[s])} · ${esc(t.unit)}</span><h2>${esc(t.name)}</h2><div class="pt-meta">Asked ${t.n} times${t.dr ? ` · DRMGR ${t.dr}×` : ''}${tier ? ` · Priority: ${tier === 'vh' ? 'Very high' : tier === 'h' ? 'High' : 'Moderate'}` : ''}</div></div>`;
    const qs = [['ESSAY', '15 marks'], ['SN', '5 marks'], ['SA', '2 marks']].map(([c, l]) => (t.q[c] || []).length ? `<div class="pt-q"><b>${l}:</b><ol>${pqHtml((t.q[c] || []).slice().sort((a, b) => (b.c || 1) - (a.c || 1)), c === 'SA' ? 6 : 5)}</ol></div>` : '').join('');
    if (qs) h += `<section class="pt-box"><h4>Questions asked</h4>${qs}</section>`;
    if (A[id]) {
      h += dgKeys(id).map(dgFig).join('');
      h += `<div class="pt-ans">${answerHtml(id)}</div>`;
      const a = A[id];
      if (a.recall && a.recall.length) h += `<section class="pt-box"><h4>Quick recall</h4><ol>${a.recall.map(r => `<li><b>${esc(r[0])}</b> – ${esc(r[1])}</li>`).join('')}</ol></section>`;
      if (a.mcq && a.mcq.length) h += `<section class="pt-box"><h4>MCQs with answers</h4><ol>${a.mcq.map(m => `<li>${esc(m.q)}<div class="pt-opts">${(m.o || m.opts || []).map((o, i) => `<span class="${i === (m.a ?? m.ans) ? 'ok' : ''}">${'abcd'[i]}) ${esc(o)}</span>`).join('')}</div></li>`).join('')}</ol></section>`;
    }
    const ch = chapterList(id); if (ch.length) h += `<p class="pt-ref">Textbook: ${ch.map(c => esc(c[1] + ' – ' + c[2])).join('; ')}</p>`;
    return h + '</article>';
  }
  function printPaper(p, title) {
    return `<section class="pt-paper"><h3>${esc(title)}</h3>${p.map(sec => `<h4>${esc(sec.t)}${sec.m ? ` <span class="muted">(${esc(sec.m)})</span>` : ''}</h4><ol>${sec.items.map(it => `<li>${esc(it.q).replace(/\n/g, '<br>')}${it.opts ? `<div class="pt-opts">${it.opts.map((o, i) => `<span>${'abcd'[i]}) ${esc(o)}</span>`).join('')}</div>` : ''}${it.tid && T(it.tid) ? `<div class="pyr">Answer: ${it.opts ? 'option ' + 'abcd'[it.ans] + ' – ' : ''}see “${esc(shortName(T(it.tid).name))}”</div>` : ''}</li>`).join('')}</ol>`).join('')}</section>`;
  }
  function vPrint(kind) {
    document.body.classList.add('printing');
    const stamp = new Date().toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });
    if (SUBJ.includes(kind)) {
      const S0 = C.subjects[kind];
      let h = `<section class="pt-cover s-${kind}"><div class="pt-logo">VII Sem Prep</div><h1>${esc(S0.name)}</h1><p class="pt-sub">Full exam notes · PYQs with years · full answers · diagrams</p><p>${esc((examList().find(e => e.s === kind && e.kind !== 'model') || {}).label || '')}</p><p class="muted">Generated ${esc(stamp)} · notmymeritbutbygracedevolpers.github.io/vii-sem-prep</p></section>`;
      h += `<section class="pt-toc"><h2>Contents</h2>${S0.units.map(u => `<div class="pt-tu"><b>${esc(u.name)}</b><ol>${u.topics.map(id => `<li>${esc(T(id).name)}</li>`).join('')}</ol></div>`).join('')}</section>`;
      S0.units.forEach(u => { h += `<h1 class="pt-unit">${esc(u.name)}</h1>` + u.topics.map(printTopic).join(''); });
      if (kind === 'CHN' && window.CHNFACTS) h += `<h1 class="pt-unit">CHN quick facts</h1>` + factsBody('', 'all');
      return `<div class="print-doc">${h}</div>`;
    }
    if (kind === 'plan') {
      let h = `<section class="pt-cover"><div class="pt-logo">VII Sem Prep</div><h1>Study plan</h1><p class="pt-sub">Day-by-day plan with topics and time slots</p><p class="muted">Generated ${esc(stamp)}</p></section>`;
      h += `<section class="pt-box"><h4>Exam timetable</h4><table class="tbl"><tr><th>Exam</th><th>Date</th><th>Time</th></tr>${examList().map(e => `<tr><td>${esc(e.label)}</td><td>${esc(fmt(e.date))}</td><td>${esc(e.time || '')}</td></tr>`).join('')}</table></section>`;
      h += `<table class="tbl pt-plan"><tr><th>Date</th><th>Plan</th><th>Topics</th></tr>${C.plan.map(d => `<tr><td><b>${esc(fmt(d.date))}</b></td><td>${esc(d.title || d.kind || '')}</td><td>${(d.blocks || []).map(b => `<div><b>${esc(SHORT[b.subj] || b.subj || '')}${b.slot ? ' · ' + esc(b.slot) : ''}</b>: ${(b.topics || []).map(id => T(id) ? esc(shortName(T(id).name)) : '').filter(Boolean).join('; ')}</div>`).join('') || esc(d.note || '')}</td></tr>`).join('')}</table>`;
      return `<div class="print-doc">${h}</div>`;
    }
    if (kind === 'guide') {
      let h = `<section class="pt-cover"><div class="pt-logo">VII Sem Prep</div><h1>Full exam guide</h1><p class="pt-sub">CHN II · NR&S · OBG I & II</p><p class="muted">Generated ${esc(stamp)}</p></section>`;
      h += `<section class="pt-box"><h4>How to write for full marks</h4><ul><li>15 marks: definition → introduction → 5–7 headings with points → one labelled diagram or table → conclusion. About 6–7 pages.</li><li>5 marks: definition + 4–5 headings with 2–3 points each + one small diagram or table. 1–1½ pages.</li><li>2 marks: definition + 3–4 points, no introduction. Half a page.</li><li>Underline key words, number your headings, leave space between sections and draw diagrams in pencil with labels.</li></ul></section>`;
      SUBJ.forEach(s => {
        const X0 = AN && AN.subjects[s]; if (!X0) return;
        h += `<h1 class="pt-unit">${esc(C.subjects[s].name)}</h1>`;
        if (X0.trends) h += `<section class="pt-box"><h4>What the papers show</h4><ul>${X0.trends.map(x => `<li>${esc(x)}</li>`).join('')}</ul></section>`;
        if (X0.units) h += `<section class="pt-box"><h4>Unit weightage</h4><table class="tbl"><tr><th>Unit</th><th>% of marks</th><th>Times asked</th></tr>${X0.units.map(u => `<tr><td>${esc(u[0])}</td><td>${esc(u[1])}%</td><td>${esc(u[3])}</td></tr>`).join('')}</table></section>`;
        [['vh', 'Very high priority'], ['h', 'High priority'], ['m', 'Moderate priority']].forEach(([k, l]) => { const L = (X0.tiers || {})[k] || []; if (L.length) h += `<section class="pt-box"><h4>${l}</h4><ol>${L.map(x => `<li><b>${esc(x.q)}</b> <span class="muted">(${esc(x.fmt || '')})</span><div class="pyr">${esc(x.why || '')}</div></li>`).join('')}</ol></section>`; });
        if (X0.must) h += `<section class="pt-box"><h4>Must revise the night before</h4><ul>${X0.must.map(m => `<li><b>${esc(T(m[0]) ? shortName(T(m[0]).name) : m[0])}</b> – ${esc(m[1])}</li>`).join('')}</ul></section>`;
        if (X0.paper) h += printPaper(X0.paper, 'Predicted university paper – ' + SHORT[s]);
        (window.MODELPAPERS || []).filter(p => p.s === s).forEach(p => { h += printPaper(p.secs, p.title); });
      });
      if (window.CHNFACTS) h += `<h1 class="pt-unit">CHN quick facts</h1>` + factsBody('', 'all');
      return `<div class="print-doc">${h}</div>`;
    }
    return '<div class="card empty">Unknown document.</div>';
  }
  function vDownloads() {
    let h = `<div class="card"><h1>${ic('download')} PDF notes</h1><p class="small muted">Big printable PDFs made from everything in the app. Read them here, save them, or open the copy in your Google Drive.</p></div>`;
    h += `<div class="pdf-grid">${PDFS.map(p => `<div class="card pdfc"><div class="pdf-ic">${ic(p.k === 'plan' ? 'map' : p.k === 'guide' ? 'target' : 'book')}</div><div style="min-width:0"><h3>${esc(p.t)}</h3><p class="small muted">${esc(p.d)}</p><div class="row"><button class="btn sm pri" data-act="pdf-open" data-f="${esc(p.f)}" data-t="${esc(p.t)}">${ic('eye')} Read</button><a class="btn sm" href="${esc(p.f)}" download>${ic('download')} Download</a>${((window.PDFDRIVE || {})[p.k] || []).map((id, i, L) => `<a class="btn sm" href="https://drive.google.com/file/d/${esc(id)}/view" target="_blank" rel="noopener">${ic('ext')} Drive${L.length > 1 ? ' part ' + (i + 1) : ''}</a>`).join('')}</div></div></div>`).join('')}</div>`;
    h += `<p class="small"><a href="https://drive.google.com/drive/folders/${esc((window.PDFDRIVE || {}).folder || '')}" target="_blank" rel="noopener">${ic('ext')} Open the PDF folder in Google Drive</a></p>`;
    h += `<p class="tiny muted">The study plan PDF uses the default plan. To print your own adjusted plan, open Plan and use your browser's Print / Save as PDF.</p>`;
    return h;
  }
  /* in-app PDF reader (pdf.js, works inside the Android app too) */
  let pdfLib = null;
  function loadPdfJs() {
    if (pdfLib) return Promise.resolve(pdfLib);
    return new Promise((res, rej) => { const sc = document.createElement('script'); sc.src = 'vendor/pdfjs/pdf.min.js'; sc.onload = () => { pdfLib = window.pdfjsLib; pdfLib.GlobalWorkerOptions.workerSrc = 'vendor/pdfjs/pdf.worker.min.js'; res(pdfLib); }; sc.onerror = rej; document.head.appendChild(sc); });
  }
  async function openPdf(url, title) {
    const m = document.createElement('div'); m.className = 'dgv pdfv';
    m.innerHTML = `<div class="dgv-top"><b>${esc(title)}</b><div class="dgv-btns"><span class="tiny muted pv-pg"></span><button class="iconbtn sm" data-pz="-1" aria-label="Zoom out">−</button><button class="iconbtn sm" data-pz="1" aria-label="Zoom in">+</button><a class="iconbtn sm" href="${esc(url)}" download aria-label="Download">${ic('download')}</a><button class="iconbtn sm" data-act="closemodal" aria-label="Close">${ic('close')}</button></div></div><div class="dgv-body pv-body"><div class="pv-load">Opening… large notes take a few seconds.</div></div>`;
    document.body.appendChild(m);
    const body = m.querySelector('.pv-body'), pg = m.querySelector('.pv-pg');
    let z = 1, doc = null, io = null;
    const draw = async (cv) => { if (cv.dataset.done === String(z)) return; const p = await doc.getPage(+cv.dataset.n); const w = body.clientWidth - 24; const v0 = p.getViewport({ scale: 1 }); const sc = (w / v0.width) * z; const v = p.getViewport({ scale: sc * (window.devicePixelRatio || 1) }); cv.width = v.width; cv.height = v.height; cv.style.width = (v.width / (window.devicePixelRatio || 1)) + 'px'; await p.render({ canvasContext: cv.getContext('2d'), viewport: v }).promise; cv.dataset.done = String(z); };
    const layout = () => { body.querySelectorAll('canvas').forEach(cv => { cv.dataset.done = ''; cv.style.width = ((body.clientWidth - 24) * z) + 'px'; cv.style.height = ((body.clientWidth - 24) * z * 1.414) + 'px'; }); };
    m.addEventListener('click', e => { const b = e.target.closest('[data-pz]'); if (!b) return; z = Math.min(3, Math.max(1, z + (+b.dataset.pz) * 0.5)); layout(); body.querySelectorAll('canvas').forEach(cv => { const r = cv.getBoundingClientRect(); if (r.bottom > 0 && r.top < innerHeight) draw(cv); }); });
    try {
      const lib = await loadPdfJs(); doc = await lib.getDocument({ url, disableRange: true }).promise;
      body.innerHTML = Array.from({ length: doc.numPages }, (_, i) => `<canvas class="pv-page" data-n="${i + 1}"></canvas>`).join(''); layout();
      io = new IntersectionObserver(es => es.forEach(en => { if (en.isIntersecting) draw(en.target); }), { root: body, rootMargin: '600px 0px' }); pg.textContent = '1 / ' + doc.numPages;
      body.querySelectorAll('canvas').forEach(cv => io.observe(cv));
      let st = null; body.addEventListener('scroll', () => { clearTimeout(st); st = setTimeout(() => { const top = body.getBoundingClientRect().top + 60; const c = [...body.querySelectorAll('canvas')].find(cv => cv.getBoundingClientRect().bottom > top); if (c) pg.textContent = c.dataset.n + ' / ' + doc.numPages; }, 120); }, { passive: true });
    } catch (e) { body.innerHTML = `<div class="pv-load">Could not open the PDF here. <a href="${esc(url)}" download>Download it</a> instead.</div>`; }
  }

  /* ------------------------------------------------------------------ SYLLABUS */
  function subjSeg(base, s, extra) { return `<div class="seg" role="tablist">${SUBJ.map(x => `<button role="tab" aria-selected="${x === s}" data-go="#/${base}/${x}${extra || ''}">${SHORT[x]}</button>`).join('')}</div>`; }
  function vSyllabus(s) {
    s = C.subjects[s] ? s : 'OBG';
    const sj = C.subjects[s], ids = coreTopics(s), l = ids.filter(learned).length, ready = ids.filter(id => A[id]).length;
    let h = `<div class="sticky">${subjSeg('syllabus', s)}</div><div class="phead s-${s}"><div class="pt"><div class="eyebrow">${esc(sj.code || '')} · INC 2021 syllabus</div><h1>${esc(sj.name)}</h1><p class="small">${sj.papers} papers analysed · ${sj.nq} questions mapped to topics</p>
      <div class="row small" style="margin-top:8px"><span class="chip ok">${ready}/${ids.length} answers ready</span><span class="chip br">${l}/${ids.length} learned</span><a class="chip" href="#/archive/${s}">Year-wise papers →</a><a class="chip br" href="#/predict/${s}">Predicted paper →</a><a class="chip" href="#/inc/${s}">INC syllabus →</a><a class="chip" href="#/glossary">Glossary →</a></div>${s === 'NR' ? `<p class="small muted" style="margin:8px 0 0">DRMGR-ERI NR&S paper: Section A Nursing Research (55 marks: 2×15, 2×5, 3×2, 9 MCQ) + Section B Statistics (20 marks: 2×5, 3×2, 4 MCQ).</p>` : ''}</div>${ILL(s)}</div>`;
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
      <label class="switch"><input type="checkbox" id="pyqHide" ${pyqUI.hide ? 'checked' : ''}> Hide completed</label></div><div class="row" style="margin-top:8px;gap:6px"><a class="chip br" href="#/predict/${s}">${ic('target')} Predicted paper & priority list</a><a class="chip" href="#/archive/${s}">Year-wise papers</a><a class="chip" href="#/mcq/${s}/all/pyq">PYQ MCQ practice</a></div>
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
          <div class="yrs">${srcLinks(x.tid, x.s, 8)}${x.m ? ' +' + x.m : ''}</div><div class="tiny muted">${esc(shortName(x.topic))}</div>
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
    let h = planCard() + `<div class="grid g2"><a class="card" href="#/focus"><h3 style="margin:0">${ic('clock')} Focus timer & reminders</h3><p class="tiny muted" style="margin:.3rem 0 0">Today ${hm(focusToday())} of ${pace().goal} h · alarms ${REM().filter(r => r.on).map(r => r.t).join(', ') || 'off'}</p></a><a class="card" href="#/inc/CHN"><h3 style="margin:0">${ic('book')} INC syllabus checklist</h3><p class="tiny muted" style="margin:.3rem 0 0">Tick every syllabus point as you finish it</p></a></div>` + levelPath() + `<div class="card"><h1>Sprint plan</h1><p class="small muted" style="margin-bottom:0">${C.plan.length} levels from ${fmt(C.plan[0].date)} to ${fmt(C.plan[C.plan.length - 1].date)} · model exam ${fmt((M.exams[0] || {}).date || examDate())}–${fmt((M.exams[M.exams.length - 1] || {}).date || examDate())} · university exam ${fmt(examDate(), { day: 'numeric', month: 'long', year: 'numeric' })} (${Math.max(0, diffDays(today(), examDate()))} days left). Daily blocks: A 07:00–10:00 · B 11:00–14:00 · C 16:00–19:00 · night recall 21:00.</p></div>` + planCard();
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
    h += `<div class="card"><div class="row"><span class="chip mono">${esc((sel.m ? sel.m + ' ' : '') + (sel.y || 'Year not printed'))}</span><span class="chip br">${esc(sel.u)}</span><span class="chip">${esc(sel.t)}</span>${sel.code ? `<span class="chip mono">${esc(sel.code)}</span>` : ''}</div><h2 style="margin:.5rem 0 0">${esc(C.subjects[s].name)} – ${esc(sel.t)} examination</h2>${sel.id ? `<div class="row" style="margin-top:8px"><button class="btn sm pri" data-act="preview" data-id="${esc(sel.id)}" data-title="${esc(sel.tag + ' ' + (sel.m || '') + ' ' + (sel.y || ''))}">${ic('eye')} Read original paper</button><a class="btn sm" href="https://drive.google.com/file/d/${esc(sel.id)}/view" target="_blank" rel="noopener noreferrer">${ic('ext')} Drive</a></div>` : sel.url ? `<a class="small" href="${esc(sel.url)}" target="_blank" rel="noopener noreferrer">${/youtube\.com|youtu\.be/.test(sel.url) ? 'Source video (YouTube) ↗' : 'Original paper on the university website ↗'}</a>` : ''}${sel.src ? `<p class="small muted" style="margin:6px 0 0">${esc(sel.src)}</p>` : ''}</div>`;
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
    if (an.length) h += `<div class="card"><h3>${ic('book')} Matching answer sections <span class="cnt">${an.length}</span></h3>${an.map(e => `<div class="qitem"><a href="#/topic/${e.id}/ans/${e.si}" style="font-weight:800">${esc(SHORT[subjOf(e.id)])} › ${esc(shortName(e.t))} · ${esc(e.sh)} →</a><div class="small muted" style="margin-top:3px">${esc(e.snip)}${e.snip.length >= 218 ? '…' : ''}</div></div>`).join('')}</div>`;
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
    document.body.classList.remove('printing');
    switch (p[0]) {
      case 'home': html = vHome(); break;
      case 'level': html = vLevel(p[1]); break;
      case 'quiz': html = vQuiz(p[1]); break;
      case 'flash': html = vFlash(decodeURIComponent(p[1] || '')); break;
      case 'topic': html = vTopic7(p[1], p[2]); tab = 'syllabus'; break;
      case 'syllabus': html = vSyllabus(p[1]); tab = 'syllabus'; break;
      case 'pyq': html = vPyq(p[1], p[2]); tab = 'pyq'; break;
      case 'sprint': html = vSprint(); tab = 'sprint'; break;
      case 'mocks': html = vMocks(); tab = 'practice'; break;
      case 'mock': html = vMock(p[1], p[2]); tab = 'practice'; break;
      case 'archive': html = vArchive(p[1], p[2]); tab = 'pyq'; break;
      case 'predict': html = vPredict(p[1], p[2]); tab = 'pyq'; break;
      case 'practice': html = vPractice(); tab = 'practice'; break;
      case 'mcq': html = vMcq(p[1], p[2], p[3]); tab = 'practice'; break;
      case 'papers': html = vPapers(); tab = 'practice'; break;
      case 'paper': html = vPaper(p[1]); tab = 'practice'; break;
      case 'focus': html = vFocus(); tab = 'sprint'; break;
      case 'inc': html = vInc(p[1]); tab = 'syllabus'; break;
      case 'glossary': html = vGlossary(params.get('q')); tab = 'syllabus'; break;
      case 'diagrams': html = vDiagrams(); tab = 'syllabus'; break;
      case 'facts': html = vFacts(params.get('q'), p[1]); tab = 'syllabus'; break;
      case 'profile': html = vProfile(); tab = 'home'; break;
      case 'downloads': html = vDownloads(); tab = 'home'; break;
      case 'print': html = vPrint(p[1]); tab = 'home'; setTimeout(() => document.querySelectorAll('.print-doc details').forEach(d => { d.open = true; }), 0); break;
      case 'syncsetup': html = vSyncSetup(); tab = 'home'; setTimeout(loadScript, 30); break;
      case 'revise': html = vRevise(); break;
      case 'model': html = vModel(p[1]); tab = 'practice'; break;
      case 'search': html = vSearch(params.get('q')); break;
      case 'methods': html = vMethods(); break;
      case 'settings': html = vSettings(); break;
      default: html = vHome();
    }
    main.innerHTML = html;
    renderChrome(tab);
    chromeTitle(ROOTS[p[0]] ? p[0] : p[0]);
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
    if (!e.target.closest('[data-act],a,button,.dgv')) { const fg = e.target.closest('figure.dgm'); if (fg) { openDiagram(fg); return; } }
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
      case 'closemodal': (b.closest('.modal') || b.closest('.dgv')).remove(); return;
      case 'term': openTerm(b.dataset.t); return;
      case 'sync-now': syncNow(true); return;
      case 'pdf-open': openPdf(b.dataset.f, b.dataset.t); return;
      case 'prof-switch': switchProfile(b.dataset.id); return;
      case 'prof-add': welcomeModal(true); return;
      case 'copy-script': { const t = (document.getElementById('gsCode') || {}).textContent || ''; if (navigator.clipboard) navigator.clipboard.writeText(t).then(() => toast('Script copied'), () => toast('Select the text and copy')); else toast('Select the text and copy'); return; }
      case 'mk': S.mk = b.dataset.k; save(); break;
      case 'showmore': { const ol = b.previousElementSibling; if (ol) ol.classList.add('all'); b.remove(); return; }
      case 'why-goal': { const p = pace(); showAlarm('Why ' + p.goal + ' h today?', p.bind ? `About ${Math.round(p.need * 10) / 10} h a day finishes every remaining topic, MCQs and one timed paper before ${p.bind.label} (${fmt(p.bind.date)}).${p.over ? ' That is more than 10 h – do very-high and high priority topics first.' : ''} Change it in Timer → Daily target.` : 'All exams are complete.', [['Open timer', 'go-focus']]); return; }
      case 'go-focus': document.querySelectorAll('.alarm').forEach(x => x.remove()); location.hash = '#/focus'; return;
      case 'ft-task': ftStart(Number(b.dataset.min) || 50, b.dataset.label, b.dataset.go2); if (b.dataset.go2) { location.hash = b.dataset.go2; return; } break;
      case 'ft-50': case 'ft-25': case 'ft-break': document.querySelectorAll('.alarm').forEach(x => x.remove()); if (a === 'ft-break') ftStart(10, 'Break', '', 'break'); else ftStart(a === 'ft-50' ? 50 : 25, 'Focus block', FT().go); break;
      case 'ft-preset': ftStart(Number(b.dataset.min), b.dataset.mode === 'break' ? 'Break' : (FT().label && FT().mode === 'focus' ? FT().label : 'Focus block'), FT().go, b.dataset.mode); break;
      case 'ft-pause': ftPause(); break;
      case 'ft-resume': ftResume(); break;
      case 'ft-stop': ftStop(); toast('Logged – today ' + hm(focusToday())); break;
      case 'ft-full': { const el = document.documentElement; if (el.requestFullscreen) el.requestFullscreen().catch(() => { }); if (!ftRunning() && !FT().left) ftStart(50, 'Focus block', ''); if (location.hash !== '#/focus') { location.hash = '#/focus'; return; } break; }
      case 'go-home': document.querySelectorAll('.alarm').forEach(x => x.remove()); location.hash = '#/home'; return;
      case 'notif-on': if ('Notification' in window) Notification.requestPermission().then(p => { toast(p === 'granted' ? 'Notifications on' : 'Notifications blocked – allow them in browser settings'); rerender(); }); return;
      case 'rem-add': REM().push({ id: 'r' + Date.now().toString(36), t: '08:00', l: 'Study time', on: true }); save(); syncNativeReminders(); break;
      case 'rem-del': S.rem = REM().filter(r => r.id !== id); save(); syncNativeReminders(); break;
      case 'rem-test': beep(); notify('Test reminder', 'Reminders are working.'); showAlarm('⏰ Test alarm', 'This is how your reminders will look and sound.', [['Start 50-min focus', 'ft-50']]); return;
      case 'mp-del': MYP().splice(Number(id), 1); save(); break;
      case 'mq-ans': { if (!MQ) return; const x = MQ.list[MQ.i]; if (!x || MQ.ans[MQ.i] != null) return; const j = Number(b.dataset.j), ok = j === x.a; MQ.ans[MQ.i] = j; if (ok) MQ.ok++; X('mres', {})[mkey(x)] = ok ? 1 : 0; const ms = X('mstat', {}); const d0 = ms[today()] = ms[today()] || { n: 0, ok: 0 }; d0.n++; if (ok) d0.ok++; if (!S.days.includes(today())) S.days.push(today()); award('M:' + mkey(x), ok ? 2 : 1, true); save(); break; }
      case 'mq-next': if (MQ) MQ.i++; break;
      case 'mq-again': MQ = null; break;
      case 'mq-len': S.mqLen = Number(b.dataset.n); MQ = null; save(); break;
      case 'pt-start': { const t = X('ptimer', {}); t[id] = { end: Date.now() + Number(b.dataset.h) * 36e5, dur: Number(b.dataset.h) * 36e5 }; save(); toast('Timer started – ' + b.dataset.h + ' hours'); break; }
      case 'pt-stop': { const t = X('ptimer', {}); delete t[id]; save(); break; }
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
    if (el.id === 'paperKey') { paperUI.key = el.checked; rerender(); return; }
    if (el.id === 'paperDone') { const p = X('pstat', {}); const o = p[el.dataset.id] = p[el.dataset.id] || {}; o.done = el.checked; if (el.checked) award('MP:' + el.dataset.id, 40); save(); rerender(); return; }
    if (el.id === 'paperScore') { const p = X('pstat', {}); const o = p[el.dataset.id] = p[el.dataset.id] || {}; o.score = el.value.replace(/[^0-9.]/g, ''); save(); toast('Score saved'); return; }
    if (el.id === 'goalH') { S.goalH = el.value; save(); rerender(); return; }
    if (el.dataset.remOn) { const r = REM().find(x => x.id === el.dataset.remOn); if (r) { r.on = el.checked; save(); syncNativeReminders(); } return; }
    if (el.dataset.remT) { const r = REM().find(x => x.id === el.dataset.remT); if (r && /^\d\d:\d\d$/.test(el.value)) { r.t = el.value; save(); syncNativeReminders(); toast('Reminder set for ' + el.value); } return; }
    if (el.dataset.mp != null && el.type === 'checkbox') { const L = MYP(), x = L[Number(el.dataset.mp)]; if (x) { x.done = el.checked; if (el.checked) award('MY:' + today() + ':' + x.x, 3, true); save(); rerender(); } return; }
    if (el.dataset.syl) { const t = X('syl', {}); if (el.checked) t[el.dataset.syl] = 1; else delete t[el.dataset.syl]; save(); rerender(); return; }
    if (el.id === 'plan-start') { let v = el.value; if (!/^\d{4}-\d\d-\d\d$/.test(v)) return; if (v < PLAN_MIN) v = PLAN_MIN; if (v > PLAN_MAX) v = PLAN_MAX; planCfg().start = v; save(); rebuildPlan(); toast('Plan re-made from ' + fmt(v)); rerender(); return; }
    if (el.id === 'exd') { S.exam = el.value; save(); toast('Exam date saved'); return; }
    if (el.id === 'imp' && el.files[0]) {
      const r = new FileReader();
      r.onload = () => { try { const o = JSON.parse(r.result); if (typeof o !== 'object' || !o.topics) throw 0; S = Object.assign(blank(), o); S.migrated = 1; rebuildPlan(); save(); applyTheme(); toast('Progress imported'); rerender(); } catch (x) { toast('That file is not a progress backup'); } };
      r.readAsText(el.files[0]);
    }
  });
  let inT;
  document.addEventListener('submit', e => {
    const fid = e.target.id;
    if (fid === 'welcomeForm') { e.preventDefault(); submitWelcome(e.target); return; }
    if (fid === 'pinForm') { e.preventDefault(); setPin(e.target); return; }
    if (fid === 'syncUrlForm') { e.preventDefault(); const v = String(new FormData(e.target).get('url') || '').trim(); if (v && !/^https:\/\/script\.google(usercontent)?\.com\//.test(v)) { toast('That does not look like an Apps Script web-app link'); return; } sset('vii-sync-url', v); toast(v ? 'Sync link saved' : 'Sync link removed'); if (v) pullRemote(false).then(got => { if (!got) queueSync(500); }); rerender(); return; }
  });
  document.addEventListener('submit', e => { if (e.target.id === 'mpForm') { e.preventDefault(); const v = (document.getElementById('mpIn').value || '').trim(); if (!v) return; MYP().push({ x: v.slice(0, 140), done: false }); save(); rerender(); setTimeout(() => { const i = document.getElementById('mpIn'); if (i) i.focus(); }, 30); } });
  document.addEventListener('input', e => {
    const el = e.target;
    if (el.dataset.remL) { clearTimeout(inT); inT = setTimeout(() => { const r = REM().find(x => x.id === el.dataset.remL); if (r) { r.l = el.value; save(); syncNativeReminders(); } }, 500); }
    if (el.id === 'factq') { clearTimeout(inT); inT = setTimeout(() => { const fb = document.getElementById('factBody'); if (fb) fb.innerHTML = factsBody(el.value, fb.dataset.g); }, 200); }
    if (el.id === 'glsearch') { clearTimeout(inT); inT = setTimeout(() => { history.replaceState(null, '', '#/glossary?q=' + encodeURIComponent(el.value)); document.getElementById('glResults').innerHTML = glossResults(el.value); }, 200); }
    if (el.dataset.note) { clearTimeout(inT); inT = setTimeout(() => { S.notes[el.dataset.note] = el.value; save(); }, 400); }
    if (el.id === 'pyqSearch') { pyqUI.q = el.value; const p = location.hash.split('/'); const s = C.subjects[p[2]] ? p[2] : 'OBG', c = p[3] || 'ESSAY'; document.getElementById('pyqResults').innerHTML = pyqResults(pyqItems()[s][CATS.some(x => x[0] === c) ? c : 'ESSAY'], c); }
    if (el.id === 'gsearch') { clearTimeout(inT); inT = setTimeout(() => { history.replaceState(null, '', '#/search?q=' + encodeURIComponent(el.value)); document.getElementById('searchResults').innerHTML = searchResults(el.value); }, 250); }
  });
  if (window.matchMedia) { const mq = matchMedia('(prefers-color-scheme: dark)'); if (mq.addEventListener) mq.addEventListener('change', applyTheme); }
  function jumpSec() { const p = location.hash.replace(/^#\/?/, '').split('/'); if (p[0] !== 'topic' || p[3] == null) return false; const el = document.getElementById('sec-' + p[3]); if (!el) return false; const y = el.getBoundingClientRect().top + window.scrollY - 76; window.scrollTo({ top: y, behavior: 'instant' }); el.classList.add('flash'); return true; }
  window.addEventListener('hashchange', () => { route(); if (!jumpSec()) window.scrollTo({ top: 0, behavior: 'instant' }); main.focus({ preventScroll: true }); });
  window.__closeActiveModal = function() { const m = document.querySelector('.dgv,.modal'); if (m) { m.remove(); return true; } return false; };
  applyTheme(); route(); setTimeout(jumpSec, 50);
  (() => { // cloud sync link shared by the class rep: ?sync=https://script.google.com/...
    try { const q = new URLSearchParams(location.search), su = q.get('sync'); if (su && /^https:\/\/script\.google\.com\//.test(su)) { sset('vii-sync-url', su); history.replaceState(null, '', location.pathname + location.hash); setTimeout(() => toast('Cloud sync link added'), 800); } } catch (e) { }
    if (!curProf()) setTimeout(() => { if (!location.hash.startsWith('#/print')) welcomeModal(); }, 600);
    else setTimeout(() => pullRemote(true), 1500);
  })();
  if ('serviceWorker' in navigator && /^https?:$/.test(location.protocol)) navigator.serviceWorker.register('sw.js').catch(() => { });
})();
