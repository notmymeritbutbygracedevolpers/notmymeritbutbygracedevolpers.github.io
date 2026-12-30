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
  Object.values(A).forEach(x => { if (!x) return; if (typeof x.mnemonic === 'string') x.mnemonic = { title: 'Memory trick', x: x.mnemonic }; x.recall = (x.recall || []).map(r => Array.isArray(r) ? r : r && typeof r === 'object' ? [r.q || r.question || '', r.a || r.answer || ''] : [String(r), '']).filter(r => r[0]); x.defs = x.defs || []; x.mcq = x.mcq || []; });
  // three topics that arrived without a unit: give each its place in the syllabus
  [['CHN-51', 'CHN', 'Unit II – RMNCH+A in community'], ['OBG-60', 'OBG', 'OBG I – Anatomy, physiology, fetal development'], ['NR-26', 'NR', 'Unit VIII – Communication & utilization of research']].forEach(([id, s, un]) => {
    const sj = C.subjects[s], t = sj.topics[id], to = sj.units.find(u => u.name === un); if (!t || !to || to.topics.includes(id)) return;
    sj.units.forEach(u => { u.topics = u.topics.filter(x => x !== id); }); to.topics.push(id); t.unit = un;
  });
  /* tidy question text that came from scanned papers (OCR noise, stray marks); positions stay the same so ticks are kept */
  const OCR_CUT = [' 2K OK', ' NN J', ' SECTION-', ' Pere waadth', ' _ _ &S. Women', ' fo oo NON', ' : os DPN', ' ie-ap', ' i ee tO', ' a >_', ' | DN', ' labou :', ' P19', ' weed el', ' UTE', ' i | \\ io', ' Long Answer Question (ANY', ' P.O. 62801'];
  function tidyQ(x) {
    let t = String(x); OCR_CUT.forEach(c => { const i = t.indexOf(c); if (i > 12) t = t.slice(0, i); });
    t = t.replace(/\$?12\^\{\\text\{th\}\}\$?/g, '12th').replace(/type \| error/g, 'type I error').replace(/\s*(\||')?\s*P\.?T\.?O\.?.*$/, '');
    t = t.replace(/\s*[|}_~]\s*'?\d{1,2}\s*\.\s+[A-Z].*$/, '').replace(/[[{]\s*0?(\d{1,2})\s*[\]})]/g, '($1 marks)').replace(/\(0(\d)\)/g, '($1 marks)').replace(/\\/g, ' ');
    t = t.replace(/^\s*\[?Section [A-Z]\]?\s*/i, '').replace(/^\s*[~_|&\s—–-]+/, '').replace(/[|~]+/g, ' ').replace(/_{4,}/g, '____').replace(/(^|\s)_{1,3}(?=\s|$)/g, ' ').replace(/\s*[—-]{2,}\s*/g, ' ').replace(/[€©¢¥]\)/g, 'c)').replace(/\(\s*\)/g, '').replace(/\s+(OR|,|;|:|=)\s*$/, '').replace(/\s+([.,;:?])/g, '$1').replace(/\s{2,}/g, ' ').trim();
    return t.length > 8 ? t : String(x);
  }
  const badQ = (c, raw) => c !== 'MCQ' && (/\[\s*[|_\]]|\[\|\]|\[__\]/.test(raw) || /\b[aA][).].{2,90}\b[bB][).].{2,90}\b[cC][).].{2,90}\b[dD][).]/.test(raw) && raw.length < 260 && !/explain|describe|discuss|define|write|enumerate|list|mention|state|what/i.test(raw) || /_?B\. .{3,50}C\. .{3,60}D\. /.test(raw));
  let hidQ = 0;
  SUBJ.forEach(s => Object.values(C.subjects[s].topics).forEach(t => Object.entries(t.q || {}).forEach(([c, l]) => (l || []).forEach(q => { if (badQ(c, q.t)) { q.hide = 1; hidQ++; } q.t = tidyQ(q.t); }))));
  AR.forEach(p => Object.values(p.secs || {}).forEach(l => (l || []).forEach(q => { q[0] = tidyQ(q[0]); })));
  let KEY = 'vii-prep-v2';
  const main = document.getElementById('main');
  let tick = null;

  /* ------------------------------------------------------------------ icons */
  const I = {
    chevd: '<path d="m6 9 6 6 6-6"/>',
    info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>',
    grid: '<rect x="3" y="3" width="7" height="7" rx="1.5"/><rect x="14" y="3" width="7" height="7" rx="1.5"/><rect x="3" y="14" width="7" height="7" rx="1.5"/><rect x="14" y="14" width="7" height="7" rx="1.5"/>',
    folder: '<path d="M3 6a2 2 0 0 1 2-2h4l2 3h8a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
    doc: '<path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8z"/><path d="M14 3v5h5M8.500 12h7M8.500 15h7M8.500 18h4"/>',
    sheet: '<rect x="4" y="3" width="16" height="18" rx="2"/><path d="M4 9h16M4 15h16M10 9v12"/>',
    image: '<rect x="3" y="4" width="18" height="16" rx="2.500"/><circle cx="8.500" cy="9.500" r="1.800"/><path d="M21 16l-5-5-9 9"/>',
    library: '<path d="M4 4v16M8 4v16M12 4h4v16h-4zM18.500 5l2.500 14.500"/>',
    cloudoff: '<path d="M3 3l18 18M9 6a6 6 0 0 1 8.700 4H18a4 4 0 0 1 3 6.600M6 8.500A5 5 0 0 0 6 18h10"/>',
    user: '<circle cx="12" cy="8" r="4"/><path d="M4 21c1-4.500 4-6.500 8-6.500s7 2 8 6.500"/>',
    abc: '<path d="M3 17l4-10 4 10M4.300 14h5.400"/><path d="M14 7v10h3.500a2.700 2.700 0 0 0 0-5.400H14 17a2.300 2.300 0 0 0 0-4.600z"/>',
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
  const nm = { ESSAY: ['essay', 'essays'], SN: ['short note', 'short notes'], SA: ['short answer', 'short answers'], MCQ: ['MCQ', 'MCQs'] }, ks = Object.keys(nm).filter(c => as[c]); if (!ks.length) return '';
  return `<span class="asked">Asked in ${ks.map(c => `${as[c]} ${nm[c][as[c] > 1 ? 1 : 0]}`).join(', ')}</span>`;
}
  function secLink(id, q) {
    const a = A[id]; if (!a || !q.x || !q.x.length || q.x.some(i => !a.sections[i])) return '';
    return `<span class="seclink">${q.x.map(i => `<a href="#/topic/${id}/ans/${i}">${esc(shortName(a.sections[i].h).slice(0, 38))}</a>`).join(' ')}</span>`;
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
  
  function openDrivePreview(fileId, title) { openLink('https://drive.google.com/file/d/' + fileId + '/view', title || 'Textbook'); }
  function openDocPreview(docId, title) { openLink('https://docs.google.com/document/d/' + docId + '/edit', title || 'Google Doc'); }
  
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
  const TABS = [['home', 'Home', 'home'], ['syllabus', 'Learn', 'book'], ['practice', 'Practise', 'quiz'], ['pyq', 'PYQs', 'file'], ['library', 'Library', 'library']];
  function renderChrome(tab) {
  const dark = document.documentElement.dataset.theme === 'dark', p = curProf();
  document.getElementById('topActions').innerHTML = `${S.ft && S.ft.end ? `<a class="pill ft-pill" href="#/focus" title="Focus timer running">${ic('clock')} <b data-ft>--:--</b></a>` : ''}<a class="iconbtn" href="#/search" aria-label="Search">${ic('search')}</a><button class="iconbtn" data-act="theme" aria-label="Switch to ${dark ? 'light' : 'dark'} theme">${ic(dark ? 'sun' : 'moon')}</button><a class="ava" href="#/profile" aria-label="My profile">${p ? esc(p.name.trim()[0].toUpperCase()) : ic('user')}</a>`;
  document.getElementById('nav').innerHTML = TABS.map(([k, l, icn]) => `<button role="tab" aria-selected="${k === tab}" data-go="#/${k}">${ic(icn)}<span>${l}</span></button>`).join('');
}

  /* ------------------------------------------------------------------ HOME */
  const QUOTES = ['Small daily wins beat last-minute marathons.', 'Write the headings first – the points follow.', 'You don\'t have to be great to start, but you have to start to be great.', 'One level a day = the whole syllabus by exam day.', 'Recall, don\'t re-read. Your brain grows when it struggles a little.', 'Discipline is choosing what you want most over what you want now.', 'Every ★★★ topic you finish is marks in the bank.'];
  
  function ringSvg(p, size, stroke, col) {
    const r = (size - stroke) / 2, c = 2 * Math.PI * r, off = c * (1 - p / 100);
    return `<svg width="${size}" height="${size}" viewBox="0 0 ${size} ${size}" aria-hidden="true"><circle cx="${size / 2}" cy="${size / 2}" r="${r}" stroke="rgba(255,255,255,.25)" stroke-width="${stroke}" fill="none"/><circle cx="${size / 2}" cy="${size / 2}" r="${r}" stroke="${col || '#fff'}" stroke-width="${stroke}" fill="none" stroke-linecap="round" stroke-dasharray="${c.toFixed(1)}" stroke-dashoffset="${off.toFixed(1)}"/></svg>`;
  }
  /* ------------------------------------------------------------------ MODEL EXAM: teacher's questions, plan chooser, timetable */
  function tqItem(x) {
    if (!x) return '';
    const on = !!S.checks['tq:' + x.id], main = x.tids.find(t => A[t]) || x.tids[0], ex = (M.exams || []).find(e => e.subj === x.s);
    const asked = x.n ? `<span class="chip ${x.n >= 5 ? 'hot' : 'ok'}" title="Past-paper questions on this same point, counted across all collected papers">${x.n}× in past papers</span>` : `<span class="chip">Not in past papers</span>`;
    const secs = Object.entries(x.sec || {}).flatMap(([tid, is]) => A[tid] ? is.filter(i => A[tid].sections[i]).map(i => `<a href="#/topic/${tid}/ans/${i}">${esc(shortName(A[tid].sections[i].h).slice(0, 42))}</a>`) : []).join(' ');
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
    if ((M.exams || []).length) h += `<h3>${ic('edit')} Revision (model) exam · ${esc(M.time || '1–3 PM')} · all units</h3><div class="exrow">${M.exams.map(e => examChip(e, t0)).join('')}</div><a class="small" href="#/model/CHN" style="display:inline-block;margin-top:8px">Teacher's questions for these papers</a>`;
    if (Array.isArray(C.exams) && C.exams.length) h += `<h3 style="margin-top:14px">${ic('clock')} University exam · FN 10 AM – 1 PM</h3><div class="exrow">${C.exams.map(e => examChip(e, t0)).join('')}</div>`;
    return h + `${window.VIIApp ? '<p class="tiny muted" style="margin:8px 0 0">Home-screen widgets: long-press your home screen → Widgets → VII Sem Prep.</p>' : ''}</div>`;
  }
  function planCard() {
    const c = planCfg(), first = C.plan[0], last = C.plan[C.plan.length - 1];
    const opts = [['model', 'Option 1 · Model exam first', "Teacher's questions for the 4–6 Jan revision exam first (CHN II, OBG + top NR topics), then the rest of the syllabus, 3 mocks and the university exams."],
      ['full', 'Option 2 · Original full plan', 'Your original plan: the whole syllabus in the same topic order, re-timed from your start date. The model-exam days stay free for the exam.']];
    return `<div class="card plan-card"><div class="row between"><h3 style="margin:0">${ic('target')} Choose your plan</h3><a class="small" href="#/sprint">See every day</a></div>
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
  function tcard(id) { return topicRow(id); }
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
      const pyqBody = tids.map(id => `<details class="card flat soft" style="margin:8px 0"><summary style="cursor:pointer;font-weight:800">${subjChip(subjOf(id))} ${esc(shortName(T(id).name))} <span class="small muted">· asked ${T(id).n}×</span></summary>${patternTable(id)}${studyPlanFor(id)}<div class="small" style="margin-top:10px"><b>Past questions</b> (tap a link to jump to that part of the answer):</div>${todaysPyqs(id)}<a class="small" href="#/topic/${id}/pyq">All PYQs of this topic</a></details>`).join('');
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
      if (pq.length) h += step(pq.every((q, j) => S.checks['p:' + k + ':' + j]), 'Write 1 PYQ answer per topic', 'Write it like the exam: definition → headings → points → diagram → conclusion. Then check against the answer.', pq.map((q, j) => chk('p:' + k + ':' + j, `${esc(q.t)}${q.c > 1 ? `<span class="rep">×${q.c}</span>` : ''} <a class="small" href="#/topic/${q.tid}">answer</a>`, 5)).join(''));
    } else if (d.kind === 'answer') {
      const body = d.blocks.map((b, bi) => `<div class="small muted" style="margin-top:10px;font-weight:800">${subjChip(b.subj)} Block ${esc(b.slot)}</div>` +
        b.essays.map((q, j) => chk(`w:${k}:${bi}:e${j}`, `<b>Essay:</b> ${esc(q.t)}${q.n > 1 ? `<span class="rep">×${q.n}</span>` : ''} ${q.tid ? `<a class="small" href="#/topic/${q.tid}">answer</a>` : ''}`, 8)).join('') +
        b.notes.map((q, j) => chk(`w:${k}:${bi}:n${j}`, `Short note: ${esc(q.t)}${q.n > 1 ? `<span class="rep">×${q.n}</span>` : ''} ${q.tid ? `<a class="small" href="#/topic/${q.tid}">answer</a>` : ''}`, 4)).join('') +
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
      }).join('')}${m.tid && ans != null ? `<a class="tiny" href="#/topic/${m.tid}">Review topic</a>` : ''}</div>`;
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
    return `<div class="st-links">${r.sec.filter(i => a.sections[i]).map(i => `<a href="#/topic/${r.tid}/ans/${i}" onclick="var m=this.closest('.modal');if(m)m.remove()">${esc(other)}${esc(a.sections[i].h.slice(0, 48))}</a>`).join('')}</div>`;
  }
  function answerHtml(id, qContext, opt) {
  const a = A[id], pg = opt && opt.page, pr = opt && opt.print;
  if (!a) return '<div class="notice">Structured answer not found for this topic.</div>';
  let h = '';
  if (qContext && qContext.q) h += `<div class="q-exact-banner"><div class="row between" style="margin-bottom:4px"><span class="chip pri">${esc(qContext.cat || 'University question')}</span>${qContext.src ? `<span class="tiny muted">${esc(qContext.src)}</span>` : ''}</div><div class="q-exact-text"><b>Question:</b> ${esc(qContext.q)}</div></div>`;
  if (!pg && !pr && a.sections.length > 1) h += `<details class="synopsis-box"><summary><b>${a.sections.length} headings to write</b></summary><ol class="syn-list">${a.sections.map((s, i) => `<li><a href="javascript:void(0)" onclick="this.closest('.box').querySelector('#sec-${i}')?.scrollIntoView({behavior:'smooth',block:'start'})">${esc(s.h)}</a></li>`).join('')}</ol></details>`;
  h += introHtml(id);
  a.defs.forEach(d => { const gen = /general/i.test(d.by); h += `<div class="defn"><span class="by">${gen ? 'Definition.' : 'According to ' + esc(d.by) + ','}</span> ${esc(d.x)}</div>`; });
  a.sections.forEach((s, i) => {
    const bd = pr ? '' : askedBadge(id, i);
    h += `<details class="ans-sec" id="${pr ? 's-' + id + '-' : 'sec-'}${i}" open><summary class="h"><span class="n">${i + 1}</span><h3>${esc(s.h)}</h3></summary>${bd ? `<div class="askrow">${bd}</div>` : ''}<div class="ans-body">`;
    s.subs.forEach(b => { if (b.h) h += `<div class="subh">${esc(b.h)}</div>`; h += itemsHtml(b.items); });
    h += `</div></details>`;
  });
  h += xtraHtml(id) + conclHtml(id);
  if (!pr && a.ref) h += `<p class="refbar">Written from: ${esc(a.ref)}</p>`;
  if (!pr && a.summaryTable && a.summaryTable.length) h += `<details class="more"><summary>Short answers to ${a.summaryTable.length} questions from past papers</summary><div class="tblwrap"><table class="tbl"><tbody>${a.summaryTable.map(r => `<tr><td><b>${esc(r.q)}</b><div class="small">${esc(r.ans)}</div>${stLinks(r, id)}</td></tr>`).join('')}</tbody></table></div></details>`;
  if (!pr && (a.diagramPrompt || a.overallVisualPrompt)) h += `<details class="more"><summary>Prompts to make a picture with an AI tool</summary>${[a.diagramPrompt, a.overallVisualPrompt].filter(Boolean).map(x => `<p class="small">${esc(x)}</p><button class="btn sm" data-act="copy-prompt" data-text="${esc(x)}">Copy</button>`).join('')}</details>`;
  return pr ? h : termify(h, 60);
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
  if (!t || !a) { toast('Answer not available for this question.'); return; }
  const m = document.createElement('div'); m.className = 'modal q-ans-modal s-' + subjOf(tid);
  m.innerHTML = `<div class="box q-ans-box" role="dialog" aria-modal="true" aria-label="Exam answer"><div class="dgv-top"><button class="iconbtn sm" data-act="closemodal" aria-label="Back">${ic('arrowl')}</button><div class="vw-t"><b>${esc(shortName(t.name))}</b><span>${esc(SHORT[subjOf(tid)])}</span></div><a class="btn sm pri" href="#/topic/${tid}/ans">Full topic</a></div><div class="q-ans-scroll">${answerHtml(tid, { q: qText, cat: catLabel, src: srcLabel })}</div></div>`;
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
    return `<details class="q-ans-prev"><summary>${ic('eye')} Quick answer${sec ? ' – ' + esc(sec.h) : ''}</summary><div class="q-ans-body">${def}${ptsHtml}${frame}<div style="margin-top:6px"><a class="btn sm pri" href="#/topic/${id}/ans/${si}">Open full answer</a></div></div></details>`;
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
    const pal = ['#0A5C5A', '#B8336A', '#3F7D20', '#2B5FB8', '#B4540A', '#6B4AA0', '#0E7490', '#806200', '#A33B2A', '#3D4F6B'];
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
    const fsBtn = isFull ? '' : `<div class="row between" style="margin-bottom:6px"><span class="tiny muted">Slide sideways, or open full screen</span><button class="btn sm" data-act="fullmap" data-id="${esc(id)}">${ic('expand')} Fullscreen</button></div>`;
    return `${fsBtn}<div class="dgm mindmap"><svg viewBox="0 0 ${W} ${H}" style="min-width:680px;width:100%" role="img" aria-label="Spider diagram of ${esc(t.name)}"><defs><linearGradient id="mmg" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#083F3E"/><stop offset="1" stop-color="#0A5C5A"/></linearGradient></defs>${g}</svg><div class="cap">Redraw it from memory: centre, ${n} headings, then sub-points</div></div>`;
  }

  /* ------------------------------------------------------------------ TOPIC PAGE */
  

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
    return `<div class="card"><div class="row between"><h2 style="margin:0">My own list</h2><span class="small muted">${L.filter(x => x.done).length}/${L.length}</span></div>
      <div class="myplan">${L.map((x, i) => `<div class="mp-row ${x.done ? 'done' : ''}"><label class="chk ${x.done ? 'done' : ''}"><input type="checkbox" data-mp="${i}" ${x.done ? 'checked' : ''}><span class="tx">${esc(x.x)}</span></label><button class="iconbtn" data-act="mp-del" data-id="${i}" aria-label="Remove">${ic('close')}</button></div>`).join('') || '<p class="tiny muted" style="margin:6px 0">Add your own targets – e.g. "Finish PPH answer", "30 OBG MCQs", "Revise BMW colour codes".</p>'}</div>
      <form class="row" id="mpForm" style="margin-top:8px;flex-wrap:nowrap"><input type="text" id="mpIn" placeholder="Add a task for today…" aria-label="New task" style="flex:1"><button class="btn sm pri" type="submit">Add</button></form></div>`;
  }

  /* ---------- HOME (coach, v6 – replaced by the bento home in v7) */
  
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
    if (a != null) h += `<div class="mq-fb ${a === x.a ? 'ok' : 'no'}"><b>${a === x.a ? '✓ Correct' : '✗ Correct answer: ' + String.fromCharCode(65 + x.a) + '. ' + esc(x.o[x.a])}</b>${x.why ? `<p class="small" style="margin:4px 0 0">${esc(x.why)}</p>` : ''}<div class="small" style="margin-top:6px">Source: ${mqSrc(x)}</div>${x.t && T(x.t) ? `<a class="tiny" href="#/topic/${x.t}/ans">Revise: ${esc(shortName(T(x.t).name))}</a>` : ''}</div><div class="row" style="justify-content:flex-end;margin-top:10px"><button class="btn pri" data-act="mq-next">${MQ.i + 1 >= L.length ? 'See score' : 'Next question'} →</button></div>`;
    else h += `<div class="tiny muted" style="margin-top:8px">Source shown after you answer.</div>`;
    h += `</div><div class="row center small" style="gap:6px"><span class="muted">Questions per round</span>${[10, 20, 50].map(n => `<button class="chip ${Number(S.mqLen || 20) === n ? 'br' : ''}" data-act="mq-len" data-n="${n}">${n}</button>`).join('')}</div>`;
    return h;
  }

  /* ---------- PRACTICE hub & MODEL PAPERS */
  function vPractice() {
  const due = dueList().length, tq = tqProgress(), ne = nextExam();
  let h = `<section class="blk"><div class="blk-h"><h2>MCQs</h2><span class="cnt">${MB.length} questions</span></div>${(ne ? [ne.s, ...SUBJ.filter(x => x !== ne.s)] : SUBJ).map(s => { const L = MB.filter(x => x.s === s), st = mcqStats(L); return `<div class="mq s-${s}"><div class="row between"><a href="#/mcq/${s}"><b>${esc(SHORT[s])}</b></a><span class="small muted">${st.done ? `${st.done} of ${L.length} done, ${Math.round(st.ok / st.done * 100)}% correct` : `${L.length} questions`}</span></div><div class="bar"><i style="width:${Math.round(st.done / L.length * 100)}%"></i></div><div class="row"><a class="btn sm pri" href="#/mcq/${s}/all/mix">Start 20 mixed</a><a class="btn sm" href="#/mcq/${s}/all/pyq">Past papers only</a><a class="btn sm" href="#/mcq/${s}">By chapter</a></div></div>`; }).join('')}</section>`;
  h += `<section class="blk lib"><div class="blk-h"><h2>Remember</h2></div>${lrow({ t: 'Flashcards', d: due ? `${due} topic${due > 1 ? 's' : ''} due today` : 'Nothing due. Learn a topic to start', href: '#/flash/due', icon: 'cards' })}${lrow({ t: 'Revision list', d: 'Day 1, 3 and 7 after learning', href: '#/revise', icon: 'repeat' })}</section>`;
  h += `<section class="blk lib"><div class="blk-h"><h2>Write</h2></div>${lrow({ t: 'Teacher’s questions', d: `${tq.done} of ${tq.total} prepared`, href: '#/model/' + ((ne && ne.s) || 'CHN'), icon: 'checksq' })}${lrow({ t: 'Predicted papers', d: 'Most likely questions with reasons', href: '#/predict/' + ((ne && ne.s) || 'CHN') + '/paper', icon: 'spark' })}${lrow({ t: 'Mock papers', d: 'Three hours with a timer', href: '#/mocks', icon: 'clock' })}</section>`;
  return h + papersList();
}
  function papersList() {
  return SUBJ.slice().sort((a, b) => (S_EXAM(a) || {}).date > (S_EXAM(b) || {}).date ? 1 : -1).map(s => { const L = MPAP.filter(p => p.s === s); return L.length ? `<section class="blk lib s-${s}"><div class="blk-h"><h2>${esc(SHORT[s])} model papers</h2><span class="cnt">${L.length}</span></div>${L.map(p => { const st = X('pstat', {})[p.id] || {}; return lrow({ t: p.title.replace(/^.*· /, ''), d: `${p.marks} marks, ${p.secs.length} sections`, href: '#/paper/' + p.id, icon: 'edit', end: st.done ? `<span class="chip ok">Done${st.score ? ' ' + esc(st.score) + '/' + p.marks : ''}</span>` : '' }); }).join('')}</section>` : ''; }).join('');
}
  function vPapers() { return `<h1 class="ph1">Model papers</h1><p class="muted ph1s">Built in the DRMGR-ERI pattern from your teachers’ lists and the most repeated questions. Write one in the time given, then open the answers.</p>` + papersList(); }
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
      return part.replace(re, (m, pre, term) => { const g = GLMAP.get(term.toLowerCase()); if (!g || seen.has(g.t) || n >= (maxN || 60)) return m; if (term === term.toLowerCase() && g.t !== g.t.toLowerCase() && g.t.length <= 5) return m; seen.add(g.t); n++; return `${pre}<span class="term" role="button" tabindex="0" data-act="term" data-t="${esc(g.t)}">${term}</span>`; });
    }).join('');
  }
  function openDiagram(fig) {
    const svgEl = fig.querySelector('svg'); if (!svgEl) return;
    const cap = (fig.querySelector('.cap') || {}).textContent || 'Diagram';
    const m = document.createElement('div'); m.className = 'dgv';
    m.innerHTML = `<div class="dgv-top"><button class="iconbtn sm" data-act="closemodal" aria-label="Back">${ic('arrowl')}</button><div class="vw-t"><b>${esc(cap)}</b></div><div class="dgv-btns"><button class="iconbtn sm" data-z="-1" aria-label="Zoom out">−</button><button class="iconbtn sm" data-z="1" aria-label="Zoom in">+</button></div></div><div class="dgv-body"><div class="dgv-in" style="width:100%">${svgEl.outerHTML}</div></div>`;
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
    L.slice(0, q ? 400 : 1000).forEach(g => { const L0 = g.t[0].toUpperCase(); if (!q && L0 !== cur) { cur = L0; h += `<div class="gl-letter">${esc(L0)}</div>`; } h += `<div class="gl-item"><b>${esc(g.t)}</b><span>${esc(g.m)}</span>${g.tid && T(g.tid) ? `<a class="tiny" href="#/topic/${g.tid}/ans">${subjChip(subjOf(g.tid))} ${esc(shortName(T(g.tid).name).slice(0, 40))}</a>` : ''}</div>`; });
    return h || '<div class="card empty">No term found.</div>';
  }
  function vGlossary(q) {
    return `<div class="phead"><div class="pt"><div class="eyebrow">Glossary · ${GL.length} terms</div><h1>Big words, simple meanings</h1><p class="small">Every highlighted word inside an answer can be tapped for its meaning. Learn the definitions here – they are easy 2-mark answers.</p></div>${ILL('archive')}</div>
      <div class="card" style="position:sticky;top:64px;z-index:5"><input type="search" id="glsearch" value="${esc(q || '')}" placeholder="Search a term – e.g. AMTSL, sampling, IPHS" aria-label="Search glossary"></div><div class="card gl-list" id="glResults">${glossResults(q)}</div>`;
  }

  /* ---------- full-mark writing guide (top of the answer tab) */
  function fullMarkCard(id) {
  const a = A[id], f = FMK.fm[id]; if (!a) return '';
  return `<details class="blk fold fullmark"><summary><h2>How to write it for full marks</h2></summary>${a.write ? `<p class="fm-split">${esc(a.write)}</p>` : ''}<ol class="fm-steps">${f ? `<li><span class="fm-k">Start with</span><span>${esc(f.i)}</span></li>` : ''}<li><span class="fm-k">Headings</span><span class="fm-heads">${a.sections.map((x, i) => `<button data-act="toc-go" data-i="${i}">${esc(x.h)}</button>`).join('')}</span></li>${f && f.d ? `<li><span class="fm-k">Draw</span><span>${esc(f.d)}</span></li>` : ''}${f && f.k.length ? `<li><span class="fm-k">Underline</span><span class="fm-kw">${f.k.map(k => `<em>${esc(k)}</em>`).join('')}</span></li>` : ''}${f ? `<li><span class="fm-k">End with</span><span>${esc(f.c)}</span></li>` : ''}</ol>${a.tip ? `<p class="small"><b>Examiner’s tip.</b> ${esc(a.tip)}</p>` : ''}</details>`;
}
  function xtraHtml(id) {
    const X1 = FMK.xtra[id]; if (!X1) return '';
    return `<div class="ans-sec xtra" id="xtra"><div class="h"><span class="n">+</span><h3>Extra textbook points – add these to score more</h3></div><div class="ans-body">${X1.map(b => `<div class="subh">${esc(b.h)}</div><ul class="pts">${b.p.map(p => `<li>${esc(p)}</li>`).join('')}</ul>`).join('')}<p class="tiny muted">Written in our own words from standard textbooks and guidelines.</p></div></div>`;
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
    let h = `<div class="ph-card"><div class="ph-k">How often it is asked</div>
      <div class="qid-grid"><div><span>Subject</span><b>${esc(SUBJ_NAME[s] || SHORT[s])}</b></div><div><span>Unit</span><b>${esc(t.unit)}</b></div><div><span>Asked</span><b>${t.n}×</b></div><div><span>DRMGR</span><b>${t.dr}×</b></div></div>
      <div class="freq"><span class="stars-l">${r.s}</span><b>${r.l}</b>${tier ? `<span class="chip ${tier === 'vh' ? 'hot' : 'br'}">${tier === 'vh' ? 'Very high priority' : tier === 'h' ? 'High priority' : 'Moderate'}</span>` : ''}</div></div>`;
    MKS.forEach(([c, m, l]) => {
      const qs = (t.q[c] || []).filter(q => !q.hide).sort((a, b) => (b.c || 1) - (a.c || 1)); if (!qs.length) return;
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
  let h = `<div class="ph-card"><div class="ph-k">Two-minute read</div><div class="flowq"><div class="fq main"><b>${esc(shortName(T(id).name))}</b></div>`;
  if (d0) h += `<div class="fq"><span>Definition</span>${esc(short1(d0.x, 220))}</div>`;
  a.sections.slice(0, 9).forEach(sc => { const p = ptsOf(sc, 3).map(x => short1(x, 80)); h += `<div class="fq"><span>${esc(sc.h)}</span>${p.length ? `<ul>${p.map(x => `<li>${esc(x)}</li>`).join('')}</ul>` : ''}</div>`; });
  if (f) h += `<div class="fq out"><span>End with</span>${esc(f.c)}</div>`;
  h += `</div></div>`;
  if (a.mnemonic) h += `<div class="mnemo"><span>${a.mnemonic.title && a.mnemonic.title !== 'Memory trick' ? 'Memory trick' : 'Remember'}</span>${a.mnemonic.title && a.mnemonic.title !== 'Memory trick' ? `<div class="w">${esc(a.mnemonic.title)}</div>` : ''}<p>${esc(a.mnemonic.x)}</p></div>`;
  if ((a.recall || []).length) h += `<div class="ph-card"><div class="row between"><div class="ph-k">Answer in your head, then tap</div><a class="btn sm" href="#/flash/t:${id}">${ic('cards')} Flashcards</a></div>${a.recall.slice(0, 12).map(r => `<details class="rc"><summary>${esc(r[0])}</summary><p>${esc(r[1])}</p></details>`).join('')}</div>`;
  const ab = abbrFor(id); if (ab.length) h += `<div class="ph-card"><div class="ph-k">Full forms</div>${abbrHtml(ab)}</div>`;
  return h;
}
  /* Phase 3 – memory outline + mind map */
  const ROMAN = ['I', 'II', 'III', 'IV', 'V', 'VI', 'VII', 'VIII', 'IX', 'X', 'XI', 'XII', 'XIII', 'XIV', 'XV'];
  function phaseOutline(id) {
    const a = A[id];
    let h = `<div class="ph-card"><div class="ph-k">${ic('list')} Write these headings first</div><div class="mol">`;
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
    if ((a.defs || []).length) h += `<div class="ph-card"><div class="ph-k">${ic('book')} Definitions to learn word for word</div>${a.defs.map(d => `<div class="pearl def"><b>${/general/i.test(d.by) ? 'Definition' : esc(d.by)}</b><span>${esc(d.x)}</span></div>`).join('')}</div>`;
    const nums = []; a.sections.forEach(sc => sc.subs.forEach(b => b.items.forEach(i => { if (i.t === 'pt' && /\d/.test(i.x) && i.x.length < 200 && nums.length < 14) nums.push([sc.h, i.x]); })));
    if (nums.length) h += `<div class="ph-card"><div class="ph-k">${ic('star')} Numbers and facts examiners look for</div>${nums.map(([hh, x]) => `<div class="pearl"><span class="pk">★</span><span>${esc(x)}<em>${esc(hh)}</em></span></div>`).join('')}</div>`;
    if (a.tip) h += `<div class="ph-card tipc"><div class="ph-k">${ic('bulb')} Examiner's tip</div><p>${esc(a.tip)}</p></div>`;
    if (f && f.k.length) h += `<div class="ph-card"><div class="ph-k">${ic('edit')} Underline these key words</div><div class="fm-kw">${f.k.map(k => `<em>${esc(k)}</em>`).join('')}</div></div>`;
    if (FMK.xtra[id]) h += `<div class="ph-card">${xtraHtml(id).replace('id="xtra"', '')}</div>`;
    h += chapterCard(id);
    return h || '<div class="card empty">No pearls yet.</div>';
  }
  /* Phase 5 – complete exam answer with 15 / 5 / 2-mark versions */
  /* ---------- textbook chapters & year-paper links (v7.5) */
  const chapterList = id => { const CH = window.CHAPTERS || {}; const out = []; (TBREF[id] || []).forEach(r => { const c = CH[r]; if (c) { out.push(c); if (/Suresh Sharma NR · Ch 07$/.test(r) && CH['Suresh Sharma NR · Ch 07B']) out.push(CH['Suresh Sharma NR · Ch 07B']); } }); return out; };
  function chapterCard() { return ''; }
  const PAPER = (() => { const m = {}; AR.forEach((p, i) => { const base = [p.tag, p.m, p.y].filter(Boolean).join(' '); [base + (p.t && p.t !== 'University' ? ' ' + p.t : ''), base, [p.u, p.m, p.y].filter(Boolean).join(' '), p.tag].forEach(k => { const key = p.s + '|' + k; if (!(key in m)) m[key] = i; }); }); return m; })();
  const paperHref = (s, label) => { const i = PAPER[s + '|' + label]; return i == null ? '' : `#/archive/${s}/${i}`; };
  const srcLinks = (tid, arr, n) => { const s = subjOf(tid); const a = (arr || []).slice(0, n || 99); return a.map(x => { const h = paperHref(s, x); return h ? `<a class="srcl" href="${h}" title="Open this year's paper">${esc(x)}</a>` : `<span class="srcl off">${esc(x)}</span>`; }).join(' ') + ((arr || []).length > a.length ? ` <span class="srcl off">+${arr.length - a.length}</span>` : ''); };
  const dgFig = k => window.DIAGRAMS && DIAGRAMS[k] ? `<figure class="dgm"><div style="max-width:720px;margin:0 auto">${DIAGRAMS[k].svg}</div><figcaption class="cap">${esc(DIAGRAMS[k].cap)}</figcaption></figure>` : '';
  const dgKeys = id => (window.DGMAP && DGMAP[id] || []).filter(k => window.DIAGRAMS && DIAGRAMS[k]);
  const dgCard = (id, n) => { const ks = dgKeys(id).slice(0, n || 9); return ks.length ? `<div class="ph-card"><div class="ph-k">${ic('map')} Diagram to draw${ks.length > 1 ? 's' : ''}</div>${ks.map(dgFig).join('')}<p class="tiny muted">Draw it neatly in pencil, label every part and give it a title – examiners give separate marks for it.</p></div>` : ''; };
  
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
  const ks = Object.keys(window.DIAGRAMS || {}), by = {}, owner = {};
  Object.entries(window.DGMAP || {}).forEach(([t, l]) => l.forEach(k => { if (!owner[k]) owner[k] = t; }));
  Object.entries(A).forEach(([t, a]) => JSON.stringify(a).replace(/"k":"(\w+)"/g, (m, k) => { if (!owner[k]) owner[k] = t; return m; }));
  ks.forEach(k => { const s = owner[k] ? subjOf(owner[k]) : 'CHN'; (by[s] = by[s] || []).push(k); });
  let h = `<div class="mapgrid">${(window.MAPS || []).map(x => `<a class="mapc s-${x.s}" href="${esc(x.file)}" data-title="${esc(x.title)}"><img src="${esc(x.file)}" alt="" loading="lazy"><b>${esc(x.title)}</b><span>${esc(x.cap)}</span></a>`).join('')}</div>`;
  ['OBG', 'CHN', 'NR'].forEach(s => { if (!by[s]) return; h += `<h2 class="sec-h">${esc(SHORT[s])} diagrams <span class="cnt">${by[s].length}</span></h2><div class="dgrid s-${s}">` + by[s].map(k => { const t = owner[k] && T(owner[k]); return `<div class="card">${dgFig(k)}${t ? `<a class="small" href="#/topic/${owner[k]}/ans">${esc(shortName(t.name))}</a>` : ''}</div>`; }).join('') + '</div>'; });
  return `<h1 class="ph1">Diagrams and maps</h1><p class="muted ph1s">${ks.length} drawings to copy in the exam and ${(window.MAPS || []).length} one-page maps. Tap one to enlarge it.</p>` + h;
}
  function phaseAnswer(id) {
  const a = A[id], f = FMK.fm[id], mk = S.mk || '15', d0 = (a.defs || [])[0], dg = dgKeys(id).length;
  let h = `<div class="mk-seg" role="tablist" aria-label="Marks">${[['15', '15 marks', 'Essay'], ['5', '5 marks', 'Short note'], ['2', '2 marks', 'Short answer']].map(([k, l, sub]) => `<button role="tab" aria-selected="${mk === k}" data-act="mk" data-k="${k}"><b>${l}</b><span>${sub}</span></button>`).join('')}</div>`;
  if (mk === '2') h += `<article class="sheetp ans2">${d0 ? `<p class="lead"><b>Definition.</b> ${esc(d0.x)}</p>` : ''}<ul class="pts">${(a.recall || []).slice(0, 4).map(r => `<li>${esc(r[1])}</li>`).join('') || a.sections.slice(0, 3).map(sc => `<li><b>${esc(sc.h)}:</b> ${esc(short1((ptsOf(sc, 1)[0] || ''), 80))}</li>`).join('')}</ul><p class="hint">Half a page. Write the definition and 3 or 4 points. No introduction.</p></article>`;
  else if (mk === '5') h += `<article class="sheetp ans5">${d0 ? `<p class="lead"><b>Definition.</b> ${esc(d0.x)}</p>` : ''}${a.sections.slice(0, 5).map((sc, i) => `<div class="a5"><h3>${i + 1}. ${esc(sc.h)}</h3><ul class="pts">${ptsOf(sc, 3).map(x => `<li>${esc(x)}</li>`).join('')}</ul></div>`).join('')}${f ? `<p><b>Draw:</b> ${esc(f.d)}</p><p><b>Conclusion:</b> ${esc(f.c)}</p>` : ''}<p class="hint">One to one and a half pages. Definition, 4 or 5 headings with 2 or 3 points each, one small diagram or table.</p></article>` + dgCard(id, 1);
  else h += fullMarkCard(id) + `<article class="sheetp">${answerHtml(id, null, { page: 1 })}</article>` + (dg ? dgCard(id) : hasInlineDg(a) ? '' : conceptCard(id)) + mapCard(id);
  const ab = abbrFor(id); if (ab.length) h += `<details class="blk fold"><summary><h2>Full forms in this answer</h2><span class="cnt">${ab.length}</span></summary>${abbrHtml(ab)}</details>`;
  return h;
}
  const SUBJ_NAME = { CHN: 'Community Health Nursing II', NR: 'Nursing Research & Statistics', OBG: 'Midwifery / OBG Nursing I & II' };
  function vTopic7(id, tab) {
  const t = T(id); if (!t) return `<div class="card empty">Topic not found. <a href="#/syllabus/OBG">See all topics</a></div>`;
  const s = subjOf(id), a = A[id], st = S.topics[id] || {}, nd = nextDue(id);
  tab = { map: 'outline', mem: 'quick' }[tab] || tab || (a ? 'ans' : 'pyq');
  let h = `<div class="topic s-${s}"><header class="t11"><p class="t11-u"><a href="#/syllabus/${s}">${esc(SHORT[s])}</a> ${esc(t.unit.replace(/^(OBG I+|CHN|NR)\s*[–:-]?\s*/i, ''))}</p><h1>${esc(t.name)}</h1>
    <p class="t11-m">Asked ${t.n} time${t.n === 1 ? '' : 's'}${t.dr ? `, <mark>${t.dr} in DRMGR papers</mark>` : ''}${t.y1 ? `, last in ${t.y1}` : ''}${TIER[id] === 'vh' ? '<span class="pr vh">Very high priority</span>' : TIER[id] === 'h' ? '<span class="pr h">High priority</span>' : ''}</p>
    <div class="t11-a">${st.learned ? `<button class="btn ok" data-act="unlearn" data-id="${id}">${ic('check')} Learned</button><button class="btn" data-act="rev" data-id="${id}">${ic('repeat')} Revised ${(st.rev || []).length} of 3</button>` : `<button class="btn pri" data-act="learn" data-id="${id}">${ic('check')} Mark learned</button>`}<button class="btn" data-act="ft-task" data-min="50" data-label="${esc('Learn: ' + shortName(t.name))}" data-go2="">${ic('play')} 50 min</button></div>${nd ? `<p class="small muted">${nd < today() ? 'Revision was due on ' + fmt(nd) : nd === today() ? 'Revision is due today' : 'Revise next on ' + fmt(nd)}</p>` : ''}</header>
    <div class="tabs7" role="tablist">${[['ans', 'Answer'], ['quick', 'Quick'], ['outline', 'Outline'], ['pearls', 'Pearls'], ['pyq', 'Questions'], ['quiz', 'Quiz']].map(([k, l]) => `<button role="tab" aria-selected="${tab === k}" data-go="#/topic/${id}/${k}">${l}</button>`).join('')}</div>`;
  if (!a && tab !== 'pyq') h += `<div class="notice">The answer comes in the next update. Study the questions meanwhile.</div>`;
  if (a && tab === 'ans') h += phaseAnswer(id) + ((S.mk || '15') === '15' ? `<button class="tocfab" data-act="toc" data-id="${id}">${ic('list')} Headings</button>` : '');
  if (a && tab === 'quick') h += phaseQuick(id);
  if (a && tab === 'outline') h += phaseOutline(id) + mapCard(id);
  if (a && tab === 'pearls') h += phasePearls(id);
  if (tab === 'pyq') h += phaseQuestions(id);
  if (a && tab === 'quiz') h += a.mcq.length ? `<div class="card"><h2>Topic quiz</h2>${mcqHtml(a.mcq.map(m => Object.assign({ tid: id }, m)), 'T' + id)}<button class="btn sm" data-act="quizreset" data-q="T${id}">${ic('reset')} Reset</button></div>` + lrow({ t: 'Chapter MCQ bank', d: 'More questions from this unit', href: `#/mcq/${s}/${T2Ui(id)}/mix`, icon: 'quiz' }) : '<div class="card empty">No quiz yet.</div>';
  h += linkedCard(id);
  h += `<details class="blk fold notes7"${S.notes[id] ? ' open' : ''}><summary><h2>My notes</h2></summary><textarea data-note="${id}" placeholder="Page numbers, extra points, your own memory tricks" aria-label="My notes">${esc(S.notes[id] || '')}</textarea></details></div>`;
  return h;
}
  const T2Ui = id => { const s = subjOf(id); const i = C.subjects[s].units.findIndex(u => u.topics.includes(id)); return i < 0 ? 'all' : i; };

  /* ---------- page titles & back button (app chrome) */
  const ROOTS = { home: 1, syllabus: 1, practice: 1, pyq: 1, library: 1 };
  const TITLES = { home: '', syllabus: 'Learn', topic: 'Answer', inc: 'INC syllabus', glossary: 'Glossary', abbr: 'Full forms', diagrams: 'Diagrams', facts: 'CHN quick facts', downloads: 'Library', library: 'Library', profile: 'My profile', syncsetup: 'Sync setup', print: 'Print', practice: 'Practise', mcq: 'MCQs', papers: 'Model papers', paper: 'Model paper', mocks: 'Mock papers', mock: 'Mock paper', model: 'Teacher’s questions', pyq: 'PYQ bank', predict: 'Predicted paper', archive: 'Year-wise papers', sprint: 'Plan', focus: 'Focus timer', level: 'Today’s plan', flash: 'Flashcards', quiz: 'Quiz', revise: 'Revision', search: 'Search', settings: 'Settings', methods: 'How to study' };
  function chromeTitle(p0) {
  const lg = document.querySelector('.logo'), tEl = lg && lg.querySelector('.txt b'), sEl = lg && lg.querySelector('.txt span'), mark = lg && lg.querySelector('.mark'); if (!tEl) return;
  const p1 = (location.hash.split('?')[0].split('/')[2] || ''), root = !p0 || !!ROOTS[p0] || !TITLES[p0], home = p0 === 'home' || !p0 || !(p0 in TITLES), hr = new Date().getHours(), p = curProf();
  tEl.textContent = home ? (p ? 'Hi, ' + p.name.trim().split(/\s+/)[0] : hr < 12 ? 'Good morning' : hr < 17 ? 'Good afternoon' : 'Good evening') : p0 === 'topic' && T(p1) ? shortName(T(p1).name) : TITLES[p0];
  if (sEl) sEl.textContent = home ? fmt(today(), { weekday: 'long', day: 'numeric', month: 'long' }) : '';
  lg.classList.toggle('back', !root); if (mark) mark.innerHTML = root ? BRANDMARK : ic('arrowl'); lg.setAttribute('aria-label', root ? 'Home' : 'Back'); document.body.dataset.page = home ? 'home' : p0; document.title = (home ? '' : tEl.textContent + ', ') + 'VII Sem Prep';
}
  document.addEventListener('click', e => {
    const lg = e.target.closest('.logo.back'); if (!lg) return;
    e.preventDefault(); e.stopPropagation();
    if (history.length > 1) history.back(); else location.hash = '#/home';
  }, true);

  /* ---------- bento HOME */
  const AVOID_SHORT = ['Phone in another room', 'No reels between blocks', 'Recall, don\'t re-read', 'Skip "moderate" topics till ★★★ done', 'No studying in bed', 'Mute group chats', 'Never skip diagram + conclusion', 'No all-nighters', 'Don\'t rewrite notes – test yourself', 'Don\'t compare with friends'];
  function vHome() {
  const ne = nextExam(), p = pace(), f = focusToday(), goalM = p.goal * 60, tasks = coachTasks(), first = tasks[0], pl = paceLine(), run = ftRunning(), s = (ne && ne.s) || 'CHN', due = dueList().length;
  let h = `<div class="home">`;
  h += `<section class="hero"><div class="hero-h">${ne ? `<h1><span class="cd" data-cd="${ne.date}T${ne.t}">${esc(cdText(ne))}</span> to ${esc(ne.label)}</h1><p>${fmt(ne.date, { weekday: 'long', day: 'numeric', month: 'long' })}, ${ne.kind === 'model' ? '1 to 3 PM' : '10 AM'}</p>` : `<h1>All papers done</h1><p>Well done. Rest now.</p>`}</div>${partograph()}<p class="hero-s ${pl[0]}">${esc(pl[1])}</p></section>`;
  h += `<a class="searchpill" href="#/search">${ic('search')}<span>Search answers, PYQs, books, diagrams</span></a>`;
  if (run) { const ft = FT(); h += `<a class="live7" href="#/focus"><span class="dot"></span><b data-ft>--:--</b><span>${esc(ft.mode === 'focus' ? short1(ft.label, 40) : 'Break')}</span>${ic('arrowr')}</a>`; }
  if (first) h += `<section class="now"><span class="now-k">Start with this</span><h2>${esc(trunc(first.t, 90))}</h2><div class="row"><a class="btn ink" href="${first.go}">${ic('book')} Open</a><button class="btn line" data-act="ft-task" data-min="${first.min}" data-label="${esc(first.t)}" data-go2="${esc(first.go)}">${ic('play')} ${first.min}-minute timer</button></div></section>`;
  h += `<section class="blk today"><div class="blk-h"><h2>Then today</h2><a href="#/level/${(C.plan[currentLevel()] || {}).date || ''}">Full plan</a></div><ul class="next7">${tasks.slice(1, 5).map(t => `<li><a href="${t.go}"><span class="n7i">${ic({ rev: 'repeat', learn: 'book', mcq: 'quiz', tq: 'checksq', paper: 'edit' }[t.k] || 'dot')}</span><span class="n7t">${esc(trunc(t.t, 80))}</span><span class="n7m">${t.min} min</span></a></li>`).join('')}</ul>
    <a class="goalrow" href="#/focus"><span><b>${hm(f)}</b> of ${p.goal} h studied</span><span class="bar"><i style="width:${Math.min(100, Math.round(f / goalM * 100))}%"></i></span><span>${streak() ? streak() + '-day streak' : 'Timer'}</span></a></section>`;
  h += `<section class="blk subjs"><div class="blk-h"><h2>Subjects</h2></div><div class="sjs">${(ne ? [ne.s, ...SUBJ.filter(x => x !== ne.s)] : SUBJ).map(subjCard).join('')}</div></section>`;
  const Q = [['#/predict/' + s, 'spark', 'Predicted'], ['#/model/' + s, 'checksq', 'Teacher’s Qs'], ['#/papers', 'edit', 'Model papers'], ['#/flash/due', 'cards', due ? `Cards (${due})` : 'Flashcards'], ['#/diagrams', 'image', 'Diagrams'], ['#/archive/' + s, 'archive', 'Year papers'], ['#/library', 'library', 'Library']];
  h += `<section class="blk quick"><div class="qk">${Q.map(([g, i, l]) => `<a href="${g}">${ic(i)}<span>${esc(l)}</span></a>`).join('')}<button data-act="tools">${ic('grid')}<span>All tools</span></button></div></section>`;
  h += `<section class="blk exams"><div class="blk-h"><h2>Exam dates</h2><a href="#/sprint">Plan</a></div><ol class="exl">${examList().map(e => `<li class="s-${e.s} ${e.date < today() ? 'done' : e.date === today() ? 'today' : ''}"><b>${parse(e.date).getDate()}</b><span>${esc(fmt(e.date, { month: 'short' }))}</span><i>${esc(SHORT[e.s])}</i><em>${e.kind === 'model' ? 'Model, 1 PM' : 'University, 10 AM'}</em></li>`).join('')}</ol></section>`;
  h += `<section class="blk mine">${myPlanCard()}</section>`;
  h += `<section class="blk avoid"><h2>Avoid today</h2><ul>${AVOID_SHORT.slice(new Date().getDate() % 7, new Date().getDate() % 7 + 3).map(x => `<li>${esc(x)}</li>`).join('')}</ul></section>`;
  if (!IN_APP && /Android/i.test(navigator.userAgent)) h += `<a class="lrow solo" href="${APK}" rel="noopener"><span class="lr-i">${ic('download')}</span><span class="lr-t"><b>Get the Android app</b><span>Alarms, home-screen widgets, full screen</span></span>${ic('arrowr')}</a>`;
  return h + `</div>`;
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
    h += `<div class="card"><h3>${ic('gear')} Cloud sync link</h3><p class="small muted">Your class rep (or you) sets up the Google Sheet once and shares the link. Paste it here.</p><form id="syncUrlForm" class="row"><input class="inp" name="url" type="url" placeholder="https://script.google.com/macros/s/…/exec" value="${esc(sget('vii-sync-url') || '')}" style="flex:1;min-width:12rem"><button class="btn" type="submit">Save link</button></form><p class="tiny muted"><a href="#/syncsetup">How to set up the Google Sheet (one-time, 5 minutes)</a></p></div>`;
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
  { k: 'OBG', f: 'pdf/OBG-Complete-Answers.pdf', t: 'Midwifery & OBG – Answer book', d: 'All 61 topics: questions with years, quick revision, diagrams, full answers' },
  { k: 'CHN', f: 'pdf/CHN-II-Complete-Answers.pdf', t: 'Community Health II – Answer book', d: 'All 52 topics, programmes, acts and committees, plus quick facts' },
  { k: 'NR', f: 'pdf/NRS-Complete-Answers.pdf', t: 'Research & Statistics – Answer book', d: 'All 27 topics with formulas, worked tables and diagrams' },
  { k: 'guide', f: 'pdf/Exam-guide.pdf', t: 'Exam guide – Priorities and papers', d: 'What to study first, predicted papers, model papers with keys, writing tips' },
  { k: 'plan', f: 'pdf/Study-plan.pdf', t: 'Study plan – Day by day', d: 'Topics and time slots to the last exam' }
];
  const pqHtml = (q, n) => (q || []).filter(x => !x.hide).slice(0, n).map(x => `<li>${esc(x.t)}${(x.c || 1) > 1 ? ` <b>(×${x.c})</b>` : ''}<span class="pyr"> – ${esc((x.s || []).slice(0, 6).join(', '))}</span></li>`).join('');
  function printTopic(id, no) {
  const t = T(id); if (!t) return '';
  const s = subjOf(id), a = A[id], tier = TIER[id], f = FMK.fm[id];
  let h = `<article class="pt-topic s-${s}"><h2 class="pt-h" id="t-${id}"><span>${no}</span>${esc(t.name)}</h2><div class="pt-meta"><span>${esc(t.unit)}</span><span>Asked ${t.n} times${t.dr ? `, ${t.dr} in DRMGR papers` : ''}</span>${tier ? `<span class="pr ${tier}">${tier === 'vh' ? 'Very high priority' : tier === 'h' ? 'High priority' : 'Moderate priority'}</span>` : ''}<a href="${appUrl('#/topic/' + id + '/ans')}">Open in the app</a></div>`;
  const qs = [['ESSAY', '15 marks'], ['SN', '5 marks'], ['SA', '2 marks']].map(([c, l]) => (t.q[c] || []).some(q => !q.hide) ? `<div class="pt-q"><b>${l}</b><ol>${pqHtml((t.q[c] || []).slice().sort((x, y) => (y.c || 1) - (x.c || 1)), c === 'SA' ? 5 : 4)}</ol></div>` : '').join('');
  if (qs) h += `<section class="pt-box"><h4>Questions asked</h4>${qs}</section>`;
  if (a) {
    if ((a.recall || []).length) h += `<section class="pt-box qr"><h4>Quick revision</h4><ol class="pt-flow">${a.recall.slice(0, 7).map(r => `<li><b>${esc(r[0])}</b> ${esc(r[1])}</li>`).join('')}</ol></section>`;
    const pe = []; if (a.mnemonic) pe.push(`<b>Memory trick:</b> ${a.mnemonic.title && a.mnemonic.title !== 'Memory trick' ? '<b>' + esc(a.mnemonic.title) + '.</b> ' : ''}${esc(a.mnemonic.x || '')}`); if (a.tip) pe.push(`<b>Examiner’s tip:</b> ${esc(a.tip)}`); if (f && f.k.length) pe.push(`<b>Underline:</b> ${f.k.map(esc).join(', ')}`);
    if (pe.length) h += `<section class="pt-box pe"><h4>Exam pearls</h4><ul>${pe.map(x => `<li>${x}</li>`).join('')}</ul></section>`;
    h += `<section class="pt-box ol"><h4>Outline to memorise</h4><ol>${a.sections.map(sc => { const k = sc.subs.filter(b => b.h).map(b => b.h); return `<li><b>${esc(sc.h)}</b>${k.length ? `<span>${k.slice(0, 7).map(esc).join('; ')}</span>` : `<span>${ptsOf(sc, 3).map(x => esc(short1(x, 44))).join('; ')}</span>`}</li>`; }).join('')}</ol></section>`;
    const ab = abbrFor(id).slice(0, 16); if (ab.length) h += `<section class="pt-box ab"><h4>Full forms</h4><p>${ab.map(([k, v]) => `<span><b>${esc(k)}</b> ${esc(v)}</span>`).join('')}</p></section>`;
    h += dgKeys(id).map(dgFig).join('') + mapsFor(id).filter(m => m.tids[0] === id).map(m => `<figure class="pt-map"><img src="${esc(m.file)}" alt="${esc(m.title)}"><figcaption>${esc(m.title)}: ${esc(m.cap)}</figcaption></figure>`).join('');
    h += `<div class="pt-ans"><h4 class="pt-dh">Full answer</h4>${answerHtml(id, null, { print: 1 })}</div>`;
    if (a.write) h += `<section class="pt-box wr"><h4>How to write it</h4><p>${esc(a.write)}${f && f.d ? ` Draw: ${esc(f.d)}` : ''}</p></section>`;
    if (a.mcq && a.mcq.length) h += `<section class="pt-box mc"><h4>MCQs</h4><ol>${a.mcq.map(m => `<li>${esc(m.q)}<div class="pt-opts">${m.o.map((o, i) => `<span class="${i === m.a ? 'ok' : ''}">${'abcd'[i]}) ${esc(o)}</span>`).join('')}</div></li>`).join('')}</ol></section>`;
  }
  const ch = chapterList(id); h += `<p class="pt-ref">${a && a.ref ? `Written from: ${esc(a.ref)}. ` : ''}${ch.length ? `Read more: ${ch.map(c => `<a href="${driveUrl(c[0])}">${esc(c[1].replace(' · ', ' ') + ', ' + chT(c))}</a>`).join('; ')}` : ''}</p>`;
  return h + '</article>';
}
  function printPaper(p, title) {
    return `<section class="pt-paper"><h3>${esc(title)}</h3>${p.map(sec => `<h4>${esc(sec.t)}${sec.m ? ` <span class="muted">(${esc(sec.m)})</span>` : ''}</h4><ol>${sec.items.map(it => `<li>${esc(it.q).replace(/\n/g, '<br>')}${it.opts ? `<div class="pt-opts">${it.opts.map((o, i) => `<span>${'abcd'[i]}) ${esc(o)}</span>`).join('')}</div>` : ''}${it.tid && T(it.tid) ? `<div class="pyr">Answer: ${it.opts ? 'option ' + 'abcd'[it.ans] + ' – ' : ''}see “${esc(shortName(T(it.tid).name))}”</div>` : ''}</li>`).join('')}</ol>`).join('')}</section>`;
  }
  function vPrint(kind) {
    document.body.classList.add('printing');
    const stamp = new Date().toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' });
    if (SUBJ.includes(kind)) return printSubject(kind);
    if (kind === 'plan') {
      let h = `<section class="pt-cover"><div class="pt-logo">VII Sem Prep</div><h1>Study plan</h1><p class="pt-sub">Day-by-day plan with topics and time slots</p><p class="muted">Generated ${esc(stamp)}</p></section>`;
      h += `<section class="pt-box"><h4>Exam timetable</h4><table class="tbl"><tr><th>Exam</th><th>Date</th><th>Time</th></tr>${examList().map(e => `<tr><td>${esc(e.label)}</td><td>${esc(fmt(e.date, { weekday: 'long', day: 'numeric', month: 'long' }))}</td><td>${e.kind === 'model' ? '1 to 3 PM' : '10 AM to 1 PM'}</td></tr>`).join('')}</table></section>`;
      h += `<table class="tbl pt-plan"><tr><th>Date</th><th>Plan</th><th>Topics</th></tr>${C.plan.map(d => `<tr><td><b>${esc(fmt(d.date))}</b></td><td>${esc(d.title || d.kind || '')}</td><td>${(d.blocks || []).map(b => `<div><b>${esc(SHORT[b.subj] || b.subj || '')}${b.slot ? ' · ' + esc(b.slot) : ''}</b>: ${(b.topics || []).map(id => T(id) ? esc(shortName(T(id).name)) : '').filter(Boolean).join('; ')}</div>`).join('') || esc(d.note || '')}</td></tr>`).join('')}</table>`;
      return `<div class="print-doc">${h}</div>`;
    }
    if (kind === 'guide') {
      let h = `<section class="pt-cover"><div class="pt-logo">VII Sem Prep</div><h1>Full exam guide</h1><p class="pt-sub">What to study first, predicted papers, model papers with answers and quick facts</p><p class="muted">Generated ${esc(stamp)}</p></section>`;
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
  
  /* in-app PDF reader (pdf.js, works inside the Android app too) */
  let pdfLib = null;
  function loadPdfJs() {
    if (pdfLib) return Promise.resolve(pdfLib);
    return new Promise((res, rej) => { const sc = document.createElement('script'); sc.src = 'vendor/pdfjs/pdf.min.js'; sc.onload = () => { pdfLib = window.pdfjsLib; pdfLib.GlobalWorkerOptions.workerSrc = 'vendor/pdfjs/pdf.worker.min.js'; res(pdfLib); }; sc.onerror = rej; document.head.appendChild(sc); });
  }
  async function openPdf(url, title, page) {
  if (location.protocol === 'file:') { window.open(url + (page > 1 ? '#page=' + page : ''), '_blank'); return; } // copy run from a folder: use the browser's own PDF viewer
  const m = document.createElement('div'); m.className = 'dgv pdfv'; m.setAttribute('role', 'dialog'); m.setAttribute('aria-modal', 'true'); m.setAttribute('aria-label', title);
  m.innerHTML = `<div class="dgv-top"><button class="iconbtn sm" data-act="closemodal" aria-label="Back">${ic('arrowl')}</button><div class="vw-t"><b>${esc(title)}</b><label class="pv-pg"><input type="number" inputmode="numeric" min="1" value="${page || 1}" aria-label="Page number" class="pv-in"><span class="pv-n"></span></label></div><div class="dgv-btns"><button class="iconbtn sm" data-pc aria-label="Contents" title="Contents">${ic('list')}</button><button class="iconbtn sm" data-pz="-1" aria-label="Zoom out">−</button><button class="iconbtn sm" data-pz="1" aria-label="Zoom in">+</button><a class="iconbtn sm" href="${esc(url)}" download aria-label="Download">${ic('download')}</a></div></div><div class="dgv-body pv-body"><div class="pv-load"><span class="spin"></span>Opening the book. Large books take a few seconds.</div></div>`;
  document.body.appendChild(m);
  const body = m.querySelector('.pv-body'), inp = m.querySelector('.pv-in'), tot = m.querySelector('.pv-n');
  let z = 1, doc = null, io = null, toc = null, ratio = 1.414; const bk = (p => p && (window.PDFMAP || {})[p.k] && p.k)(PDFS.find(p => url.endsWith(p.f)));
  const W = () => (Math.min(body.clientWidth - 16, 900)) * z;
  const pageOf = async d => { try { const x = typeof d === 'string' ? await doc.getDestination(d) : d; if (!x) return 0; return typeof x[0] === 'number' ? x[0] + 1 : (await doc.getPageIndex(x[0])) + 1; } catch (e) { return 0; } };
  const goTo = n => { const el = body.querySelector(`.pv-pgw[data-n="${Math.min(Math.max(1, n | 0), doc.numPages)}"]`); if (el) { body.scrollTop = el.offsetTop - 6; inp.value = el.dataset.n; } };
  const draw = async w => {
    if (w.dataset.done === String(z) || w.dataset.busy) return; w.dataset.busy = '1'; const zz = z;
    try {
      const p = await doc.getPage(+w.dataset.n), v0 = p.getViewport({ scale: 1 }), sc = W() / v0.width, dpr = Math.min(window.devicePixelRatio || 1, z > 1.6 ? 1.5 : 2), v = p.getViewport({ scale: sc * dpr }), cv = document.createElement('canvas');
      cv.width = v.width; cv.height = v.height; await p.render({ canvasContext: cv.getContext('2d'), viewport: v }).promise;
      const vp = p.getViewport({ scale: sc }), an = await p.getAnnotations(); w.innerHTML = ''; w.appendChild(cv);
      for (const x of an) if (x.subtype === 'Link' && (x.url || x.dest)) { const r = vp.convertToViewportRectangle(x.rect), a = document.createElement('a'); a.className = 'pv-a'; a.style.cssText = `left:${Math.min(r[0], r[2])}px;top:${Math.min(r[1], r[3])}px;width:${Math.abs(r[2] - r[0])}px;height:${Math.abs(r[3] - r[1])}px`; const hs = x.url && x.url.match(/\/vii-sem-prep\/(?:index\.html)?(#\/.*)$/); if (x.dest) { a.href = 'javascript:void 0'; a.addEventListener('click', async ev => { ev.preventDefault(); const n = await pageOf(x.dest); if (n) goTo(n); }); } else a.href = hs ? hs[1] : x.url; a.setAttribute('aria-label', x.dest ? 'Go to page' : 'Open link'); w.appendChild(a); }
      w.dataset.done = String(zz);
    } catch (e) { } delete w.dataset.busy; if (zz !== z) draw(w);
  };
  const layout = () => body.querySelectorAll('.pv-pgw').forEach(w => { w.dataset.done = ''; w.style.width = W() + 'px'; w.style.height = W() * ratio + 'px'; });
  const visible = () => { const b = body.getBoundingClientRect(); body.querySelectorAll('.pv-pgw').forEach(w => { const r = w.getBoundingClientRect(); if (r.bottom > b.top - 400 && r.top < b.bottom + 400) draw(w); }); };
  m.addEventListener('click', async e => {
    const b = e.target.closest('[data-pz]'); if (b && doc) { const cur = +inp.value, f = (body.scrollTop - (body.querySelector(`.pv-pgw[data-n="${cur}"]`) || body).offsetTop) / (W() * ratio); z = Math.min(3, Math.max(1, z + (+b.dataset.pz) * .5)); layout(); const el = body.querySelector(`.pv-pgw[data-n="${cur}"]`); if (el) body.scrollTop = el.offsetTop + f * W() * ratio; visible(); return; }
    const pg = e.target.closest('[data-pn]'); if (pg) { m.querySelector('.pv-toc').remove(); goTo(+pg.dataset.pn); return; }
    if (e.target.closest('[data-pc]') && doc) {
      const old = m.querySelector('.pv-toc'); if (old) { old.remove(); return; }
      if (!toc && bk) { toc = []; C.subjects[bk].units.forEach(u => { const f = u.topics.filter(t => PDFMAP[bk][t]); if (!f.length) return; toc.push([0, u.name.replace(/ \(also asked.*\)$/, ''), PDFMAP[bk][f[0]]]); f.forEach(t => toc.push([1, T(t).name, PDFMAP[bk][t]])); }); if (PDFMAP[bk].facts) toc.push([0, 'CHN quick facts', PDFMAP[bk].facts]); }
      if (!toc) { toc = []; const walk = async (its, d) => { for (const it of its || []) { const n = await pageOf(it.dest); if (n) toc.push([d, it.title, n]); if (d < 1) await walk(it.items, d + 1); } }; await walk(await doc.getOutline(), 0); if (toc.length && toc.filter(x => x[0] === 0).length === 1) toc = toc.filter(x => x[0] > 0).map(x => [0, x[1], x[2]]); }
      const t = document.createElement('div'); t.className = 'pv-toc'; t.style.top = m.querySelector('.dgv-top').offsetHeight + 'px'; t.innerHTML = toc.length ? toc.map(([d, x, n]) => `<button data-pn="${n}" class="d${d}"><span>${esc(x)}</span><i>${n}</i></button>`).join('') : '<p class="small muted" style="padding:10px">This PDF has no contents list. Type a page number at the top.</p>'; m.appendChild(t);
    }
  });
  inp.addEventListener('change', () => { if (doc) goTo(+inp.value || 1); inp.blur(); });
  try {
    const lib = await loadPdfJs(); doc = await lib.getDocument({ url, disableRange: true }).promise; if (!m.isConnected) return;
    const p1 = await doc.getPage(1), v1 = p1.getViewport({ scale: 1 }); ratio = v1.height / v1.width;
    body.innerHTML = Array.from({ length: doc.numPages }, (_, i) => `<div class="pv-pgw" data-n="${i + 1}"></div>`).join(''); layout(); tot.textContent = 'of ' + doc.numPages; inp.max = doc.numPages;
    io = new IntersectionObserver(es => es.forEach(en => { if (en.isIntersecting) draw(en.target); else if (en.target.dataset.done && Math.abs(+en.target.dataset.n - +inp.value) > 12) { en.target.innerHTML = ''; en.target.dataset.done = ''; } }), { root: body, rootMargin: '700px 0px' });
    if (page > 1) goTo(page); body.querySelectorAll('.pv-pgw').forEach(w => io.observe(w));
    let st = null; body.addEventListener('scroll', () => { clearTimeout(st); st = setTimeout(() => { if (document.activeElement === inp) return; const y = body.scrollTop + 80; let lo = 0; const all = body.children; let hi = all.length - 1; while (lo < hi) { const k = (lo + hi) >> 1; if (all[k].offsetTop + all[k].offsetHeight > y) hi = k; else lo = k + 1; } if (all[lo]) inp.value = all[lo].dataset.n; visible(); }, 90); }, { passive: true });
  } catch (e) { body.innerHTML = `<div class="vw-off">${ic('cloudoff')}<b>${navigator.onLine === false ? 'You are offline' : 'The book did not open'}</b><p>${navigator.onLine === false ? 'Open this book once with the internet on. After that it works offline.' : 'Check the internet and try again, or download it.'}</p><a class="btn pri" href="${esc(url)}" download>${ic('download')} Download PDF</a></div>`; }
}

  /* ------------------------------------------------------------------ SYLLABUS */
  function subjSeg(base, s, extra) { return `<div class="seg" role="tablist">${SUBJ.map(x => `<button role="tab" aria-selected="${x === s}" data-go="#/${base}/${x}${extra || ''}">${SHORT[x]}</button>`).join('')}</div>`; }
  function vSyllabus(s) {
  s = defSub(s); const sj = C.subjects[s], ids = coreTopics(s), l = ids.filter(learned).length, pdf = PDFS.find(p => p.k === s);
  const F = { all: () => true, left: id => !learned(id), vh: id => TIER[id] === 'vh', done: learned };
  let h = `<div class="sticky">${subjSeg('syllabus', s)}</div><section class="lh s-${s}"><h1>${esc(sj.name)}</h1><p><b>${l}</b> of ${ids.length} topics learned</p><div class="bar"><i style="width:${ids.length ? Math.round(l / ids.length * 100) : 0}%"></i></div><div class="lh-l"><a href="${pdf.f}" data-title="${esc(pdf.t)}">PDF book</a><a href="#/library/chapters/${s}">Textbooks</a><a href="#/predict/${s}">Predicted paper</a><a href="#/inc/${s}">INC syllabus</a></div></section>
    <div class="fchips s-${s}">${[['all', 'All'], ['left', 'Not learned'], ['vh', 'Very high priority'], ['done', 'Learned']].map(([k, t]) => `<button data-act="synf" data-v="${k}" aria-pressed="${synUI.f === k}">${t}</button>`).join('')}</div>`;
  let any = 0;
  sj.units.forEach(u => {
    if (u.name === 'Unclassified') return; const L = u.topics.filter(F[synUI.f] || F.all); if (!L.length) return; any++;
    const old = /^Older/.test(u.name), d = u.topics.filter(learned).length;
    h += `<details class="blk lib ul s-${s}" ${old && synUI.f === 'all' ? '' : 'open'}><summary><h2>${esc(u.name.replace(/ \(also asked.*\)$/, ''))}</h2><span class="cnt">${d}/${u.topics.length}</span></summary>${old ? '<p class="small muted">Older syllabus. Read these last.</p>' : ''}${L.map(topicRow).join('')}</details>`;
  });
  return h + (any ? '' : `<div class="card empty">${synUI.f === 'done' ? 'Nothing learned yet. Open a topic and press Mark learned.' : 'Nothing left in this list.'}</div>`);
}

  /* ------------------------------------------------------------------ PYQ BANK */
  let PYQ = null;
  function pyqItems() {
    if (PYQ) return PYQ; PYQ = {};
    SUBJ.forEach(s => { PYQ[s] = {}; CATS.forEach(([c]) => PYQ[s][c] = []); Object.values(C.subjects[s].topics).forEach(t => CATS.forEach(([c]) => (t.q[c] || []).forEach((q, i) => !q.hide && PYQ[s][c].push({ id: `${t.id}~${c}~${i}`, tid: t.id, topic: t.name, t: q.t, c: q.c, s: q.s || [], m: q.m || 0, d: q.d })))); });
    SUBJ.forEach(s => CATS.forEach(([c]) => PYQ[s][c].sort((a, b) => b.c - a.c || (b.d ? 1 : 0) - (a.d ? 1 : 0))));
    return PYQ;
  }
  const countGroups = () => { const P = pyqItems(); return SUBJ.reduce((a, s) => a + CATS.reduce((b, [c]) => b + P[s][c].filter(x => x.c > 1).length, 0), 0); };
  const tierOf = (c, cat) => cat === 'MCQ' ? (c >= 2 ? 1 : 2) : c >= 3 ? 1 : c === 2 ? 2 : 3;
  const TIER_META = { 1: ['Tier 1 · High yield', 'Essays/notes/answers repeated ≥ 3 times · MCQs ≥ 2 – lock these first!'], 2: ['Tier 2 · Medium', 'Asked twice (MCQ: once)'], 3: ['Tier 3 · Emerging', 'Asked once – read after Tiers 1–2'] };
  let pyqUI = { tier: 'all', hide: false, q: '' };
  function vPyq(s, cat) {
  s = defSub(s); cat = CATS.some(x => x[0] === cat) ? cat : 'ESSAY'; const all = pyqItems()[s][cat];
  return `<div class="sticky">${subjSeg('pyq', s, '/' + cat)}</div>
    <div class="libh s-${s}"><label class="searchpill in">${ic('search')}<input type="search" id="pyqSearch" placeholder="Search these questions" value="${esc(pyqUI.q)}" aria-label="Search questions"></label>
    <div class="mk-seg four" role="tablist">${CATS.map(([c]) => `<button role="tab" aria-selected="${c === cat}" data-go="#/pyq/${s}/${c}"><b>${{ ESSAY: '15 marks', SN: '5 marks', SA: '2 marks', MCQ: 'MCQs' }[c]}</b><span>${pyqItems()[s][c].length}</span></button>`).join('')}</div>
    <div class="fchips">${[['all', 'All'], ['1', cat === 'MCQ' ? 'Repeated' : 'Asked 3 or more times'], ...(cat === 'MCQ' ? [] : [['2', 'Asked twice']]), ['dr', 'DRMGR only']].map(([k, t]) => `<button data-act="tier" data-v="${k}" aria-pressed="${String(pyqUI.tier) === k}">${t}</button>`).join('')}<button data-act="pyqhide" aria-pressed="${!!pyqUI.hide}">Hide done</button></div></div>
    <div class="lk2"><a href="#/archive/${s}">Year-wise papers</a><a href="#/predict/${s}">Predicted paper</a></div><div id="pyqResults">${pyqResults(all, cat)}</div>`;
}
  function pyqResults(all, cat) {
  const q = pyqUI.q.toLowerCase().trim(), tr = String(pyqUI.tier);
  let L = all.filter(x => (tr === 'all' || (tr === 'dr' ? x.d : String(tierOf(x.c, cat)) === tr)) && (!q || (x.t + ' ' + x.topic).toLowerCase().includes(q)) && !(pyqUI.hide && S.pyq[x.id]));
  const dn = all.filter(x => S.pyq[x.id]).length, lim = pyqUI.lim || 25;
  if (!L.length) return `<div class="card empty">No question matches. Change the filter or the search word.</div>`;
  return `<p class="small muted">${L.length} question${L.length === 1 ? '' : 's'}, most repeated first. ${dn} practised.</p>${L.slice(0, lim).map(x => { const on = !!S.pyq[x.id]; return `<article class="qc s-${subjOf(x.tid)} ${on ? 'done' : ''}"><h3>${esc(x.t)}</h3><p class="qc-m">${x.c > 1 ? `<b>Asked ${x.c} times.</b> ` : ''}<a href="#/topic/${x.tid}">${esc(shortName(x.topic))}</a></p><div class="qc-s">${srcLinks(x.tid, x.s, 4)}</div><div class="row">${A[x.tid] ? `<button class="btn sm pri" data-act="open-q-ans" data-tid="${x.tid}" data-q="${esc(x.t)}" data-cat="${esc(CATN[cat] || cat)}" data-src="${esc((x.s || []).slice(0, 3).join(', '))}">See the answer</button>` : ''}<button class="btn sm ${on ? 'ok' : ''}" data-act="pyqdone" data-id="${x.id}" aria-pressed="${on}">${ic('check')} ${on ? 'Practised' : 'Mark practised'}</button></div></article>`; }).join('')}${L.length > lim ? `<button class="btn block" data-act="pyqmore">Show more (${L.length - lim} left)</button>` : ''}`;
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
    h += `<div class="sec-title"><h2>${ic('edit')} Mock papers</h2><a class="small" href="#/mocks">All mocks</a></div>`;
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
      else h += `<ol class="q-list">${qs.map(q => `<li>${esc(q.text)} ${q.tid ? `<a class="tiny" href="#/topic/${q.tid}">answer</a>` : ''}</li>`).join('')}</ol>`;
      h += `</div>`;
    });
    h += `<div class="card"><h3>After the mock</h3><div class="row"><label class="small" for="score">My score /75</label><input id="score" type="number" min="0" max="75" style="width:7rem" data-mockscore="${id}" value="${esc(r.score || '')}"><button class="btn ${r.done ? '' : 'ok'}" data-act="mockdone" data-id="${id}">${r.done ? '✓ Done (undo)' : 'Mark mock done (+40 XP)'}</button></div><p class="small muted" style="margin-bottom:0">Correct it the same evening using the topic answers; add missed points to your notes.</p></div>`;
    return h;
  }

  /* ------------------------------------------------------------------ ARCHIVE */
  function vArchive(s, idx) {
  const given = AR[+idx]; s = given && given.s === s ? defSub(s) : defSub(s);
  const list = AR.map((p, i) => Object.assign({ i }, p)).filter(p => p.s === s).sort((a, b) => ((b.y || 0) * 12 + (b.m ? MONI(b.m.slice(0, 3)) : 0)) - ((a.y || 0) * 12 + (a.m ? MONI(a.m.slice(0, 3)) : 0)));
  if (!list.length) return `<div class="sticky">${subjSeg('archive', s)}</div><div class="card empty">No papers.</div>`;
  let k = list.findIndex(p => String(p.i) === String(idx)); if (k < 0) k = Math.max(0, list.findIndex(p => p.u === 'DRMGR-ERI'));
  const sel = list[k], nw = list[k - 1], od = list[k + 1];
  const grp = [['DRMGR-ERI', 'Your university'], ['', 'Other universities']].map(([u, l]) => { const g = list.filter(p => u ? p.u === u : p.u !== 'DRMGR-ERI'); return g.length ? `<optgroup label="${l} (${g.length})">${g.map(p => `<option value="${p.i}" ${p.i === sel.i ? 'selected' : ''}>${esc(paperLbl(p) || 'Year not printed')}</option>`).join('')}</optgroup>` : ''; }).join('');
  const cats = ['ESSAY', 'SN', 'SA', 'MCQ', 'UNK'], tot = cats.reduce((a, c) => a + (sel.secs[c] || []).length, 0);
  let h = `<div class="sticky">${subjSeg('archive', s)}</div><div class="pick s-${s}"><label for="paperPick">Choose a paper</label><select id="paperPick" data-s="${s}">${grp}</select><div class="row between">${od ? `<a class="btn sm" href="#/archive/${s}/${od.i}">${ic('arrowl')} Older</a>` : '<span></span>'}<span class="small muted">${k + 1} of ${list.length}</span>${nw ? `<a class="btn sm" href="#/archive/${s}/${nw.i}">Newer ${ic('arrowr')}</a>` : '<span></span>'}</div></div>`;
  h += `<section class="blk s-${s}"><h1>${esc(paperLbl(sel))}</h1><p class="small muted">${esc(C.subjects[s].name)}${sel.code ? ', code ' + esc(sel.code) : ''}. ${tot} questions, each with its answer.${sel.src ? ' ' + esc(sel.src) : ''}</p>${sel.id ? lrow({ t: 'Original question paper', d: 'Scan in Google Drive', href: driveUrl(sel.id), icon: 'file', vt: paperLbl(sel) + ' question paper' }) : sel.url ? lrow({ t: /youtu/.test(sel.url) ? 'Source video' : 'University website', d: /youtu/.test(sel.url) ? 'YouTube' : sel.url.replace(/^https?:\/\//, ''), href: sel.url }) : ''}</section>`;
  cats.forEach(c => {
    const qs = sel.secs[c] || []; if (!qs.length) return;
    h += `<section class="blk s-${s}"><div class="blk-h"><h2>${{ ESSAY: 'Long essays', SN: 'Short notes', SA: 'Short answers', MCQ: 'MCQs', UNK: 'Other questions' }[c]}</h2><span class="cnt">${qs.length}</span></div><ol class="aq">${qs.map(q => { const tid = q[1], t = tid && T(tid); return `<li><p>${esc(q[0])}</p>${t ? `<div class="aq-l">${A[tid] ? `<button data-act="open-q-ans" data-tid="${tid}" data-q="${esc(q[0])}" data-cat="${esc(CATN[c])}" data-src="${esc(paperLbl(sel))}">Answer</button>` : ''}<a href="#/topic/${tid}">${esc(shortName(t.name))}</a></div>` : ''}</li>`; }).join('')}</ol></section>`;
  });
  return h + `<p class="small muted">Questions were read from scanned papers. If a word looks wrong, check the original.</p>`;
}
  const MONS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
  const MONI = m => MONS.indexOf(m) + 1;

  /* ------------------------------------------------------------------ REVISE, SEARCH, METHODS, SETTINGS */
  function vRevise() {
    const due = dueList();
    let h = `<div class="card"><h1>${ic('repeat')} Revision due</h1><p class="small muted" style="margin-bottom:0">Repeat each topic 1, 3 and 7 days after you learn it. Write the headings from memory, then open the answer.</p></div>`;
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
      Object.entries(t.q).forEach(([c, qs]) => qs.forEach(q => !q.hide && searchIdx.push({ k: 'q', id: t.id, c, t: q.t, n: q.c, d: q.d, x: q.t.toLowerCase() })));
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
    libData().forEach(b => searchIdx.push({ k: 'book', b, id: b.href, t: b.t, u: b.sub, x: (b.t + ' ' + (b.d || '') + ' ' + b.sub + ' ' + (b.s ? SHORT[b.s] : '')).toLowerCase() }));
    Object.entries(window.ABBREVS || {}).forEach(([k, v]) => searchIdx.push({ k: 'abbr', id: k, t: k, m: v, x: (k + ' ' + v).toLowerCase() }));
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
      h += `<div class="card"><div class="row between"><h2>Top 5 to start with</h2><a class="small" href="#/predict/${s}/priority">Full list</a></div>${X.tiers.vh.slice(0, 5).map((x, i) => `<div class="pq vh"><span class="pn">${i + 1}</span><div class="pt">${esc(x.q)}</div><div class="pw"><b>${esc(x.fmt)}.</b> ${esc(x.why)}</div><div class="pa">${ansBtn(x.tid, x.q, 'Answer', 'Very high priority')}</div></div>`).join('')}</div>`;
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
    const fts = [['all', 'All'], ['topic', 'Topics'], ['ans', 'Answer content'], ['q', 'PYQs'], ['book', 'Books and files'], ['dgm', 'Diagrams']];
    return `<div class="card"><h1 class="sr">Search</h1><div class="searchbox" style="margin-top:8px">${ic('search')}<input type="search" id="gsearch" placeholder="e.g. partograph, Pritchard, chi-square, ASHA, PPH, fetal skull" value="${esc(q || '')}" aria-label="Search everything"></div>
      <div class="seg" style="margin-top:8px">${fts.map(([k, l]) => `<button aria-selected="${searchFilter === k}" data-act="sfilt" data-v="${k}">${l}</button>`).join('')}</div></div><div id="searchResults">${searchResults(q || '')}</div>`;
  }
  function searchResults(q) {
    q = q.trim().toLowerCase(); if (q.length < 2) return `<p class="small muted">Instant search across ${Object.keys(A).length} full answers, ${SUBJ.reduce((a, s) => a + C.subjects[s].nq, 0)} PYQs, ${window.DIAGRAMS ? Object.keys(window.DIAGRAMS).length : 0} labelled diagrams, and every linked book, chapter and paper.</p>`;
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
    if (an.length) h += `<div class="card"><h3>${ic('book')} Matching answer sections <span class="cnt">${an.length}</span></h3>${an.map(e => `<div class="qitem"><a href="#/topic/${e.id}/ans/${e.si}" style="font-weight:800">${esc(SHORT[subjOf(e.id)])} › ${esc(shortName(e.t))} · ${esc(e.sh)}</a><div class="small muted" style="margin-top:3px">${esc(e.snip)}${e.snip.length >= 218 ? '…' : ''}</div></div>`).join('')}</div>`;
    const ab = searchFilter === 'all' ? hits.filter(e => e.k === 'abbr').slice(0, 6) : []; if (ab.length) h = `<div class="card"><h3>Full forms</h3>${abbrHtml(ab.map(e => [e.t, e.m]))}</div>` + h;
    if (bk.length) h += `<div class="card"><h3>Books, papers and files <span class="cnt">${bk.length}</span></h3>${bk.slice(0, 60).map(e => lrow(e.b)).join('')}</div>`;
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
      <div class="card"><h2>About</h2><p class="small">Built from ${AR.length} previous papers (DRMGR-ERI, TNMGRMU, KUHS, RGUHS, MUHS · 2009–2026). Questions are sorted into the INC 2021 syllabus. Answers are written point-wise from the standard textbooks (CBS, Park, Dutta, Suresh K Sharma) and official guidelines; check programme figures against the latest government data. Content updates arrive automatically when you're online; everything works offline after the first visit.</p>${IN_APP ? '<p class="tiny muted">You are using the Android app.</p>' : ''}<a class="btn sm" href="${esc(C.vault)}" data-title="Exam vault">Open the Drive vault</a></div>`;
  }

/* ------------------------------------------------------------------ LINKS & IN-APP VIEWER (v11)
   Every Drive, Docs, Sheets, folder, PDF, picture and video link opens in here. */
const SHARED_IDS = (() => { const s = new Set(); Object.values(window.CHAPTERS || {}).forEach(c => s.add(c[0])); Object.values(C.books || {}).forEach(l => l.forEach(b => s.add(b[2]))); return s; })();
const isShared = id => SHARED_IDS.has(id) || !!(window.BOOKS || {}).shared;
const LK = {
  file: ['PDF in Google Drive', 'file'], folder: ['Google Drive folder', 'folder'], document: ['Google Doc', 'doc'], spreadsheets: ['Google Sheet', 'sheet'], presentation: ['Google Slides', 'file'],
  video: ['YouTube video', 'play'], pdf: ['PDF', 'file'], img: ['Picture', 'image'], web: ['Website', 'ext']
};
function linkInfo(url) {
  let u; try { u = new URL(url, location.href); } catch (e) { return null; }
  const h = u.hostname, p = u.pathname; let m;
  if (h === 'drive.google.com') {
    if ((m = p.match(/\/folders\/([\w-]{15,})/))) return { k: 'folder', id: m[1], src: `https://drive.google.com/embeddedfolderview?id=${m[1]}#list`, out: `https://drive.google.com/drive/folders/${m[1]}` };
    const id = (p.match(/\/file\/d\/([\w-]{15,})/) || [])[1] || u.searchParams.get('id');
    if (id) return { k: 'file', id, src: `https://drive.google.com/file/d/${id}/preview`, out: `https://drive.google.com/file/d/${id}/view` };
  }
  if (h === 'docs.google.com' && (m = p.match(/\/(document|spreadsheets|presentation)\/d\/([\w-]{15,})/))) return { k: m[1], id: m[2], src: `https://docs.google.com/${m[1]}/d/${m[2]}/${m[1] === 'presentation' ? 'embed' : 'preview'}`, out: `https://docs.google.com/${m[1]}/d/${m[2]}/edit` };
  if (/(^|\.)youtube\.com$/.test(h) || h === 'youtu.be') { const id = u.searchParams.get('v') || (p.match(/([\w-]{11})$/) || [])[1]; if (id) return { k: 'video', id, src: `https://www.youtube-nocookie.com/embed/${id}`, out: `https://www.youtube.com/watch?v=${id}` }; }
  if (u.origin === location.origin && u.protocol === location.protocol) {
    if (/\.pdf$/i.test(p)) return { k: 'pdf', id: p, src: url, page: +(u.hash.match(/page=(\d+)/) || [])[1] || 1 };
    if (/\.(jpe?g|png|webp|svg)$/i.test(p)) return { k: 'img', id: p, src: url };
  }
  return null;
}
const DOC_LABEL = (() => { const m = {}; Object.entries((window.BOOKS || {}).t || {}).forEach(([tid, x]) => { (m[x[1]] = m[x[1]] || { l: x[0], t: [] }).t.push(tid); }); return m; })();
/* the same content inside the app, for files that only their owner can open */
function altFor(inf) {
  if (DOC_LABEL[inf.id]) { const d = DOC_LABEL[inf.id], s = subjOf(d.t[0]), cur = (location.hash.match(/^#\/topic\/([\w-]+)/) || [])[1]; if (cur && d.t.includes(cur)) return [`#/topic/${cur}/ans`, 'This answer in the app']; return [`#/syllabus/${s}`, 'Same answers in the app']; }
  const i = AR.findIndex(p => p.id === inf.id); if (i >= 0) return [`#/archive/${AR[i].s}/${i}`, 'Questions and answers in the app'];
  for (const s of SUBJ) if (((C.answerDocs || {})[s] || []).some(d => d.id === inf.id)) return [`#/syllabus/${s}`, 'Same answers in the app'];
  if (inf.id === (window.BOOKS || {}).sheet) return ['#/syllabus/CHN', 'All topics in the app'];
  return ['#/library', 'Files in the app'];
}
function openLink(url, title, opt) {
  const inf = linkInfo(url); if (!inf) { window.open(url, '_blank', 'noopener'); return; }
  title = String(title || '').replace(/\s+/g, ' ').trim() || (LK[inf.k] || LK.web)[0];
  if (inf.k === 'pdf') return openPdf(inf.src.split('#')[0], title, inf.page);
  if (inf.k === 'img') return openImage(inf.src, title);
  openFrame(inf, title, opt);
}
function openFrame(inf, title, opt) {
  const m = document.createElement('div'); m.className = 'dgv vw'; m.setAttribute('role', 'dialog'); m.setAttribute('aria-modal', 'true'); m.setAttribute('aria-label', title);
  const pub = isShared(inf.id) || inf.k === 'video', alt = opt && opt.alt ? opt.alt : pub ? null : altFor(inf), app = inf.k === 'video' ? 'YouTube' : inf.k === 'document' ? 'Google Docs' : inf.k === 'spreadsheets' ? 'Google Sheets' : 'Google Drive';
  m.innerHTML = `<div class="dgv-top"><button class="iconbtn sm" data-act="closemodal" aria-label="Back">${ic('arrowl')}</button><div class="vw-t"><b>${esc(title)}</b><span>${esc((LK[inf.k] || LK.web)[0])}</span></div><div class="dgv-btns"><button class="iconbtn sm" data-vw="reload" aria-label="Reload">${ic('reset')}</button><a class="iconbtn sm" data-out href="${esc(inf.out)}" target="_blank" rel="noopener noreferrer" aria-label="Open in ${app}" title="Open in ${app}">${ic('ext')}</a></div></div>
    <div class="vw-body"><div class="vw-load"><span class="spin"></span>Opening from ${app}</div></div>
    <div class="vw-help${pub ? ' pub' : ''}">${pub ? `<span>Page blank or slow?</span>` : `<span>This file is private. It shows only when you are signed in with the Google account that owns it.</span>`}<div class="row">${alt ? `<a class="btn sm pri" href="${esc(alt[0])}">${ic('book')} ${esc(alt[1])}</a>` : ''}<a class="btn sm" data-out href="${esc(inf.out)}" target="_blank" rel="noopener noreferrer">${ic('ext')} Open in ${app}</a></div></div>`;
  const body = m.querySelector('.vw-body');
  const load = () => {
    body.querySelectorAll('iframe,.vw-off').forEach(x => x.remove()); const ld = body.querySelector('.vw-load');
    if (navigator.onLine === false) { ld.hidden = true; body.insertAdjacentHTML('beforeend', `<div class="vw-off">${ic('cloudoff')}<b>You are offline</b><p>This file is kept in ${app} and needs the internet. Answers, PYQs, MCQs and the PDF books you have opened before work without it.</p><button class="btn pri" data-vw="reload">Try again</button></div>`); return; }
    ld.hidden = false; const f = document.createElement('iframe'); f.title = title; f.src = inf.src; f.setAttribute('allow', 'autoplay; fullscreen'); f.setAttribute('allowfullscreen', ''); f.addEventListener('load', () => { ld.hidden = true; }); body.appendChild(f);
  };
  m.addEventListener('click', e => { if (e.target.closest('[data-vw=reload]')) load(); });
  document.body.appendChild(m); load();
}
function openImage(src, title) {
  const m = document.createElement('div'); m.className = 'dgv'; m.setAttribute('role', 'dialog'); m.setAttribute('aria-modal', 'true'); m.setAttribute('aria-label', title);
  m.innerHTML = `<div class="dgv-top"><button class="iconbtn sm" data-act="closemodal" aria-label="Back">${ic('arrowl')}</button><div class="vw-t"><b>${esc(title)}</b></div><div class="dgv-btns"><button class="iconbtn sm" data-z="-1" aria-label="Zoom out">−</button><button class="iconbtn sm" data-z="1" aria-label="Zoom in">+</button><a class="iconbtn sm" href="${esc(src)}" download aria-label="Save picture">${ic('download')}</a></div></div><div class="dgv-body"><div class="dgv-in"><img src="${esc(src)}" alt="${esc(title)}"></div></div>`;
  let z = window.innerWidth < 700 ? 2 : 1; const inn = m.querySelector('.dgv-in'), setZ = () => { inn.style.width = (z * 100) + '%'; }; setZ();
  m.addEventListener('click', e => { const b = e.target.closest('[data-z]'); if (b) { z = Math.min(5, Math.max(1, z + (+b.dataset.z) * .5)); setZ(); } });
  document.body.appendChild(m);
}
const chT = c => c[2].replace(/^unit\s*\d+[\s:–-]*/i, ''); // chapter title without a doubled unit number
/* one row for any file or page */
function lrow(o) {
  const inf = o.href && !o.href.startsWith('#') ? linkInfo(o.href) : null, icn = o.icon || (inf ? (LK[inf.k] || LK.web)[1] : 'file'), out = o.href && !o.href.startsWith('#') && !inf;
  return `<a class="lrow ${o.s ? 's-' + o.s : ''}" href="${esc(o.href)}" data-title="${esc(o.vt || o.t)}"${out ? ' target="_blank" rel="noopener noreferrer"' : ''}><span class="lr-i">${ic(icn)}</span><span class="lr-t"><b>${esc(o.t)}</b>${o.d ? `<span>${esc(o.d)}</span>` : ''}</span>${o.end || ''}${ic(out ? 'ext' : 'arrowr')}</a>`;
}
const driveUrl = id => 'https://drive.google.com/file/d/' + id + '/view', docUrl = id => 'https://docs.google.com/document/d/' + id + '/edit', sheetUrl = id => 'https://docs.google.com/spreadsheets/d/' + id + '/edit', folderUrl = id => 'https://drive.google.com/drive/folders/' + id;

/* ---------- layers: every viewer, sheet and dialog closes with the Back button */
const isLayer = n => n.nodeType === 1 && (n.classList.contains('modal') || n.classList.contains('dgv') || n.classList.contains('sheet'));
const layers = () => [...document.body.children].filter(isLayer);
let layPop = false, laySelf = false, layNav = null;
function closeTop() { const l = layers(); if (!l.length) return false; l[l.length - 1].remove(); return true; }
function leaveLayers(hash) { // follow an app link from inside a layer without leaving stray Back steps
  const n = history.state && history.state.lay; const l = layers(); layPop = l.length > 0; l.forEach(x => x.remove());
  if (n) { layNav = hash; history.go(-n); } else if (location.hash === hash) rerender(); else location.hash = hash;
}
try { if (history.state && history.state.lay) history.replaceState(null, ''); } catch (e) { }
new MutationObserver(ms => {
  let add = 0, rem = 0; ms.forEach(m => { m.addedNodes.forEach(n => { if (isLayer(n)) add++; }); m.removedNodes.forEach(n => { if (isLayer(n)) rem++; }); });
  const n = layers().length; document.documentElement.classList.toggle('has-layer', n > 0);
  if (add) { try { for (let i = add; i > 0; i--) history.pushState({ lay: Math.max(1, n - i + 1) }, ''); } catch (e) { } const top = layers().pop(); const b = top && top.querySelector('[data-act=closemodal],input,button'); if (b && !top.querySelector('form')) b.focus({ preventScroll: true }); }
  if (rem) { if (layPop) layPop = false; else setTimeout(() => { const k = history.state && history.state.lay, c = layers().length; if (k && k > c) { laySelf = true; history.go(c - k); } }, 0); }
}).observe(document.body, { childList: true });
window.addEventListener('popstate', () => {
  if (layNav) { const h = layNav; layNav = null; if (location.hash === h) { rerender(); jumpSec(); } else location.hash = h; return; }
  if (laySelf) { laySelf = false; return; }
  const l = layers(); if (l.length) { layPop = true; l[l.length - 1].remove(); }
});
document.addEventListener('click', e => {
  if (e.defaultPrevented || e.button || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
  const go = e.target.closest('[data-go]'); if (go && go.closest('.modal,.dgv,.sheet')) { e.preventDefault(); e.stopPropagation(); leaveLayers(go.dataset.go); return; }
  const a = e.target.closest('a[href]'); if (!a || a.hasAttribute('download') || a.hasAttribute('data-out')) return;
  const raw = a.getAttribute('href');
  if (raw.startsWith('#/')) { if (a.closest('.modal,.dgv,.sheet')) { e.preventDefault(); e.stopPropagation(); leaveLayers(raw); } return; }
  if (/^(#|javascript:|mailto:|tel:|blob:|data:)/.test(raw)) return;
  if (!linkInfo(a.href)) return;
  e.preventDefault(); e.stopPropagation(); openLink(a.href, a.dataset.title || a.getAttribute('aria-label') || a.textContent);
}, true);

/* ------------------------------------------------------------------ HOME (v11) – the study partograph */
const firstLearned = () => { const d = Object.values(S.topics || {}).map(t => t && t.learned).filter(x => /^\d{4}-\d\d-\d\d$/.test(x || '')).sort(); return d[0] || null; };
function paceState() {
  const ids = SUBJ.flatMap(coreTopics), total = ids.length, by = {}; let n = 0;
  ids.forEach(id => { const t = S.topics[id]; if (t && t.learned) { n++; by[t.learned] = (by[t.learned] || 0) + 1; } });
  const uni = examList().filter(e => e.kind === 'uni'), endD = uni.length ? addDays(uni[0].date, -1) : '2027-01-18', last = uni.length ? uni[uni.length - 1].date : '2027-01-23';
  let st = planCfg().start; const f = firstLearned(); if (f && f < st) st = f; if (st > today()) st = today(); if (diffDays(st, endD) < 5) st = addDays(endD, -20);
  const span = diffDays(st, endD), gone = Math.min(span, Math.max(0, diffDays(st, today()))), want = total * gone / span, act = total * Math.max(0, gone - 4) / span, left = Math.max(1, diffDays(today(), endD)), need = Math.ceil((total - n) / left);
  return { total, n, by, st, endD, last, span, gone, want, act, left, need, uni };
}
function partograph() {
  const p = paceState(), W = 358, H = 196, L = 30, R = 8, T0 = 10, B = 40, pw = W - L - R, ph = H - T0 - B, days = Math.max(1, diffDays(p.st, p.last)), x = d => L + pw * d / days, y = v => T0 + ph * (1 - v / p.total);
  let g = '';
  for (let i = 0; i <= days; i++) g += `<line x1="${x(i).toFixed(1)}" y1="${T0}" x2="${x(i).toFixed(1)}" y2="${T0 + ph}" class="pg-g${i % 7 ? '' : ' b'}"/>`;
  const stp = p.total > 100 ? 20 : 10; for (let v = 0; v <= p.total; v += stp) g += `<line x1="${L}" y1="${y(v).toFixed(1)}" x2="${W - R}" y2="${y(v).toFixed(1)}" class="pg-g b"/>` + (v % (stp * 2) ? '' : `<text x="${L - 6}" y="${(y(v) + 3.6).toFixed(1)}" text-anchor="end" class="pg-t">${v}</text>`);
  const ae = Math.min(days, p.span + 4), av = p.total * (ae - 4) / p.span;
  g += `<line x1="${x(0)}" y1="${y(0)}" x2="${x(p.span).toFixed(1)}" y2="${y(p.total)}" class="pg-alert"/><line x1="${x(4).toFixed(1)}" y1="${y(0)}" x2="${x(ae).toFixed(1)}" y2="${y(av).toFixed(1)}" class="pg-action"/>`;
  const ang = Math.atan2(-ph, x(p.span) - x(0)) * 180 / Math.PI, tx = (d, off, t) => { const mx = x(d), my = y(p.total * (off ? d - 4 : d) / p.span); return `<text transform="translate(${(mx + (off ? 5 : -4)).toFixed(1)} ${(my + (off ? 9 : -5)).toFixed(1)}) rotate(${ang.toFixed(1)})" text-anchor="middle" class="pg-l">${t}</text>`; };
  g += tx(p.span * .62, 0, 'Alert') + tx(p.span * .62 + 4, 1, 'Action');
  // the student's own curve
  let cum = 0; const pts = []; const ds = Object.keys(p.by).sort(); if (!ds.length || ds[0] > p.st) pts.push([0, 0]);
  ds.forEach(d => { cum += p.by[d]; pts.push([Math.max(0, diffDays(p.st, d)), cum]); }); if (pts.length && pts[pts.length - 1][0] < p.gone) pts.push([p.gone, cum, 1]);
  if (pts.length > 1) g += `<polyline points="${pts.map(q => x(q[0]).toFixed(1) + ',' + y(q[1]).toFixed(1)).join(' ')}" class="pg-me"/>`;
  pts.forEach(q => { if (q[2]) return; const a = x(q[0]), b = y(q[1]); g += `<path d="M${(a - 4).toFixed(1)} ${(b - 4).toFixed(1)}l8 8m0-8l-8 8" class="pg-x"/>`; });
  const tx0 = x(p.gone); g += `<line x1="${tx0.toFixed(1)}" y1="${T0}" x2="${tx0.toFixed(1)}" y2="${T0 + ph}" class="pg-now"/>`;
  g += `<circle cx="${tx0.toFixed(1)}" cy="${y(cum).toFixed(1)}" r="5.5" class="pg-dot"/>`;
  g += `<text x="${Math.min(W - 60, Math.max(L, tx0)).toFixed(1)}" y="${H - 24}" class="pg-t on" text-anchor="${tx0 < L + 14 ? 'start' : 'middle'}">Today</text>`;
  p.uni.forEach((e, i) => { const a = x(diffDays(p.st, e.date)); g += `<path d="M${a.toFixed(1)} ${T0 + ph + 2}l4 7h-8z" class="pg-ex"/>`; });
  if (p.uni.length) { const a = x(diffDays(p.st, p.uni[0].date)), b = x(diffDays(p.st, p.uni[p.uni.length - 1].date)); g += `<text x="${((a + b) / 2).toFixed(1)}" y="${H - 14}" text-anchor="middle" class="pg-t on">${parse(p.uni[0].date).getDate()} to ${fmt(p.uni[p.uni.length - 1].date, { day: 'numeric', month: 'short' })}</text><text x="${((a + b) / 2).toFixed(1)}" y="${H - 2}" text-anchor="middle" class="pg-t">exams</text>`; }
  return `<svg class="pgraph" viewBox="0 0 ${W} ${H}" role="img" aria-label="Your progress: ${p.n} of ${p.total} topics learned. The alert line expects ${Math.round(p.want)} by today.">${g}</svg>`;
}
function paceLine() {
  const p = paceState(), d = Math.round(p.want - p.n);
  if (p.n >= p.total) return ['ok', 'Every topic is learned. Now revise and write papers.'];
  if (!p.n && p.gone < 1) return ['ok', `Day one. Learn ${p.need} topics a day to finish all ${p.total} by ${fmt(p.endD, { day: 'numeric', month: 'long' })}.`];
  if (d <= 0) return ['ok', `${p.n} of ${p.total} topics learned. You are on or ahead of the alert line.`];
  if (p.n >= p.act) return ['warn', `${d} topic${d === 1 ? '' : 's'} behind the alert line. ${p.need} a day gets you there by ${fmt(p.endD, { day: 'numeric', month: 'short' })}.`];
  return ['bad', `Past the action line. Learn the very-high-priority topics first, ${Math.min(p.need, 12)} a day.`];
}
const TOOLS = () => {
  const s = (nextExam() || {}).s || 'CHN', lv = (C.plan[currentLevel()] || {}).date || '';
  return [
    ['Learn', [['#/syllabus/' + s, 'book', 'Answers', 'All 140 topics, written for 15, 5 and 2 marks'], ['#/diagrams', 'image', 'Diagrams and maps', 'Drawings to copy, one-page spider maps'], ['#/glossary', 'brain', 'Glossary', 'Big words in simple English'], ['#/abbr', 'abc', 'Full forms', 'Short forms used in the answers'], ['#/facts', 'bulb', 'CHN quick facts', 'Years, committees, acts, health days'], ['#/inc/' + s, 'list', 'INC syllabus', 'Tick each point as you finish it']]],
    ['Practise', [['#/mcq/' + s, 'quiz', 'MCQs', MB.length + ' with answer keys'], ['#/mcq/' + s + '/all/pyq', 'target', 'PYQ MCQs only', 'From past university papers'], ['#/flash/due', 'cards', 'Flashcards', 'Cards due today'], ['#/revise', 'repeat', 'Revision', 'Topics to repeat on day 1, 3 and 7'], ['#/mocks', 'clock', 'Mock papers', 'Three hours, university pattern']]],
    ['Papers', [['#/predict/' + s, 'spark', 'Predicted papers', 'What is most likely, and why'], ['#/papers', 'edit', 'Model papers', 'Built from your teachers’ lists'], ['#/model/' + s, 'checksq', 'Teacher’s questions', 'For the 4 to 6 January model exams'], ['#/pyq/' + s + '/ESSAY', 'file', 'PYQ bank', 'Every question, most repeated first'], ['#/archive/' + s, 'archive', 'Year-wise papers', AR.length + ' papers, 2009 to 2026']]],
    ['Plan', [['#/level/' + lv, 'map', 'Today’s plan', 'Topics and steps for the day'], ['#/sprint', 'bolt', 'Full plan', 'Day by day to the exams'], ['#/focus', 'clock', 'Focus timer', 'Study blocks, alarms, hours']]],
    ['Files and you', [['#/library', 'library', 'Library', 'PDF books, textbooks, papers, docs'], ['#/profile', 'user', 'My profile', 'Name, PIN and sync'], ['#/settings', 'gear', 'Settings and backup', 'Theme, export, Android app'], ['#/methods', 'info', 'How to study', 'Ten methods that work']]]
  ];
};
function openTools() {
  const m = document.createElement('div'); m.className = 'sheet'; m.setAttribute('role', 'dialog'); m.setAttribute('aria-modal', 'true'); m.setAttribute('aria-label', 'All tools');
  m.innerHTML = `<div class="sh-box"><div class="sh-top"><b>All tools</b><button class="iconbtn sm" data-act="closemodal" aria-label="Close">${ic('close')}</button></div><div class="sh-body">${TOOLS().map(([h, l]) => `<h3>${esc(h)}</h3><div class="sh-grid">${l.map(([g, i, t, d]) => `<a href="${g}" class="tool">${ic(i)}<span><b>${esc(t)}</b><i>${esc(d)}</i></span></a>`).join('')}</div>`).join('')}</div></div>`;
  document.body.appendChild(m);
}
const S_EXAM = s => examList().find(e => e.s === s && e.date >= today());
function subjCard(s) {
  const ids = coreTopics(s), l = ids.filter(learned).length, pc = ids.length ? Math.round(l / ids.length * 100) : 0, e = S_EXAM(s), pdf = PDFS.find(p => p.k === s);
  return `<section class="sj s-${s}"><a class="sj-h" href="#/syllabus/${s}"><span class="sj-n"><b>${esc({ CHN: 'Community Health II', NR: 'Research & Statistics', OBG: 'Midwifery & OBG' }[s])}</b><span>${e ? `${e.kind === 'model' ? 'Model exam' : 'University exam'} ${fmt(e.date, { weekday: 'short', day: 'numeric', month: 'short' })}` : 'Exam finished'}</span></span><span class="sj-p"><b>${l}</b>/${ids.length}</span></a><div class="bar"><i style="width:${pc}%"></i></div>
    <div class="sj-l"><a href="#/syllabus/${s}">Answers</a><a href="#/pyq/${s}/ESSAY">PYQs</a><a href="#/mcq/${s}">MCQs</a><a href="#/predict/${s}/paper">Predicted</a>${pdf ? `<a href="${pdf.f}" data-title="${esc(pdf.t)}">PDF book</a>` : ''}</div></section>`;
}

/* ------------------------------------------------------------------ LIBRARY (v11) – every file, one search */
let LIB = null; const libUI = { q: '' };
function libData() {
  if (LIB) return LIB; const B = window.BOOKS || {}, P = window.PDFDRIVE || {}, L = [];
  const add = (g, sub, o) => L.push(Object.assign({ g, sub }, o));
  PDFS.forEach(p => add('books', 'Read in the app', { t: p.t, d: p.d, href: p.f, icon: 'book', s: SUBJ.includes(p.k) ? p.k : '', dl: p.f, dr: (P[p.k] || []) }));
  const seen = new Set();
  const ORDER = ['CBS CHN II', 'Vision CHN II', 'K. Park', 'CBS Midwifery', 'Myles', 'CBS NR&S', 'Suresh Sharma', 'Whole books'];
  const put = (bk, t, id, s) => { if (seen.has(id)) return; seen.add(id); add('chapters', bk, { t, href: driveUrl(id), s, vt: bk + ', ' + t, icon: 'book' }); };
  Object.entries(window.CHAPTERS || {}).forEach(([k, c]) => { const bk = c[1].split(' · ')[0], s = /NR|Suresh/.test(bk) ? 'NR' : /CHN|Park/.test(bk) ? 'CHN' : 'OBG'; put(bk, (c[1].split(' · ')[1] || '') + ' ' + chT(c), c[0], s); });
  Object.entries(C.books || {}).forEach(([u, bs]) => { const s = /^OBG/.test(u) ? 'OBG' : C.subjects.NR.units.some(x => x.name === u) ? 'NR' : 'CHN'; bs.forEach(b => { if (/whole|book|\d+ ?MB/i.test(b[1])) put('Whole books', b[0].replace(' (full book)', ''), b[2], s); else put(b[0], b[1].replace(' · ', ' '), b[2], s); }); });
  const num = t => +((t.match(/\d+/) || [0])[0]);
  L.sort((a, b) => a.g === 'chapters' && b.g === 'chapters' ? ((ORDER.indexOf(a.sub) + 99) % 99 - (ORDER.indexOf(b.sub) + 99) % 99) || a.sub.localeCompare(b.sub) || num(a.t) - num(b.t) : 0);
  const pp = {}; AR.forEach((p, i) => { if (!p.id) return; const k = p.id + p.s; if (pp[k]) { pp[k].n++; return; } pp[k] = { p, i, n: 1 }; });
  Object.values(pp).sort((a, b) => (b.p.u === 'DRMGR-ERI') - (a.p.u === 'DRMGR-ERI') || (b.p.y || 0) - (a.p.y || 0) || MONI(b.p.m || '') - MONI(a.p.m || '')).forEach(({ p, i, n }) => add('papers', SHORT[p.s], { t: [p.u, p.m, p.y].filter(Boolean).join(' ') + (p.t && p.t !== 'University' ? ', ' + p.t : ''), d: n > 1 ? `Scan with ${n} papers` : p.code ? 'Code ' + p.code : '', href: driveUrl(p.id), s: p.s, icon: 'file', go: `#/archive/${p.s}/${i}`, vt: [p.u, p.m, p.y].filter(Boolean).join(' ') + ' question paper' }));
  if (B.masterIndex) add('docs', 'Google Docs', { t: 'Master index of all answer books', d: 'Start here on a computer', href: docUrl(B.masterIndex) });
  Object.entries(DOC_LABEL).forEach(([id, x]) => { const s = subjOf(x.t[0]); add('docs', 'Google Docs', { t: `${x.l.replace(/ (\d+)$/, ' answer book $1')}`, d: x.t.slice(0, 3).map(t => shortName(T(t).name)).join(', ') + (x.t.length > 3 ? ` and ${x.t.length - 3} more` : ''), href: docUrl(id), s }); });
  SUBJ.forEach(s => ((C.answerDocs || {})[s] || []).forEach(d => add('docs', 'Google Docs', { t: d.title.replace(/^v3 /, '').replace(/ \(Numbered Exam Format\)/, ''), d: d.sub, href: docUrl(d.id), s })));
  if (B.sheet) add('docs', 'Google Sheets', { t: 'Topic tracker', d: 'All 140 topics with priority, dates and links', href: sheetUrl(B.sheet) });
  const vid = (String(C.vault).match(/folders\/([\w-]+)/) || [])[1];
  [[vid, 'Exam vault', 'Everything in one folder'], [B.folder, 'Answer books folder', 'Google Docs, printable'], [P.folder, 'PDF books folder', 'Copies of the PDF books']].concat((B.folders || []).map(f => f)).forEach(([id, t, d]) => { if (id) add('docs', 'Drive folders', { t, d, href: folderUrl(id) }); });
  Object.entries(C.notebooks || {}).forEach(([s, n]) => add('docs', 'NotebookLM (opens in a new tab)', { t: SHORT[s] + ' notebook', d: 'Ask questions, audio and mind maps', href: n.url, s, icon: 'brain' }));
  (window.MAPS || []).forEach(m => add('maps', 'Spider maps', { t: m.title, d: m.cap, href: m.file, s: m.s, img: m.file }));
  return LIB = L;
}
const LIBT = [['books', 'PDF books', 'book'], ['chapters', 'Textbooks', 'library'], ['papers', 'Past papers', 'archive'], ['docs', 'Docs and folders', 'doc'], ['maps', 'Maps', 'image']];
function libBody(tab, s, q) {
  q = (q || '').trim().toLowerCase(); let L = libData().filter(x => (q ? true : x.g === tab) && (!s || !x.s || x.s === s));
  if (q) { const w = q.split(/\s+/); L = L.filter(x => { const b = (x.t + ' ' + (x.d || '') + ' ' + x.sub).toLowerCase(); return w.every(k => b.includes(k)); }); }
  if (!L.length) return `<div class="card empty">Nothing here matches${q ? ` “${esc(q)}”` : ''}. Try a shorter word.</div>`;
  if (!q && tab === 'books') return `<div class="shelf">${L.map(x => `<article class="bk s-${x.s || 'X'}"><a class="bk-c" href="${esc(x.href)}" data-title="${esc(x.t)}"><b>${esc(x.t.replace(/ – .*/, ''))}</b><span>${esc(x.t.replace(/^.* – /, ''))}</span></a><div class="bk-m"><p>${esc(x.d)}</p><div class="row"><a class="btn sm pri" href="${esc(x.href)}" data-title="${esc(x.t)}">Read</a><a class="btn sm" href="${esc(x.dl)}" download>${ic('download')} Save</a></div></div></article>`).join('')}</div>`;
  if (!q && tab === 'maps') return `<div class="mapgrid">${L.map(x => `<a class="mapc s-${x.s}" href="${esc(x.href)}" data-title="${esc(x.t)}"><img src="${esc(x.img)}" alt="" loading="lazy"><b>${esc(x.t)}</b><span>${esc(x.d)}</span></a>`).join('')}</div><a class="lrow solo" href="#/diagrams"><span class="lr-i">${ic('image')}</span><span class="lr-t"><b>Diagrams to draw</b><span>${Object.keys(window.DIAGRAMS || {}).length} labelled drawings</span></span>${ic('arrowr')}</a>`;
  const by = new Map(); L.forEach(x => { const k = q ? (LIBT.find(t => t[0] === x.g) || [])[1] : x.sub; if (!by.has(k)) by.set(k, []); by.get(k).push(x); });
  let h = ''; [...by].forEach(([k, l], i) => { const rows = l.slice(0, 200).map(x => x.g === 'papers' ? `<div class="lr2">${lrow(x)}<a class="lr-g" href="${x.go}">Answers</a></div>` : lrow(x)).join(''); h += by.size > 1 && !q ? `<details class="blk lib" ${i === 0 || by.size < 4 || tab === 'docs' ? 'open' : ''}><summary><h2>${esc(k)}</h2><span class="cnt">${l.length}</span></summary>${rows}</details>` : `<section class="blk lib"><div class="blk-h"><h2>${esc(k)}</h2><span class="cnt">${l.length}</span></div>${rows}</section>`; });
  return h;
}
function vLibrary(tab, s) {
  tab = LIBT.some(t => t[0] === tab) ? tab : 'books'; s = C.subjects[s] ? s : '';
  return `<div class="libh"><label class="searchpill in">${ic('search')}<input type="search" id="libq" value="${esc(libUI.q)}" placeholder="Search every book, chapter, paper and doc" aria-label="Search the library"></label><div class="seg" role="tablist">${LIBT.map(([k, l, i]) => `<button role="tab" aria-selected="${k === tab}" data-go="#/library/${k}${s ? '/' + s : ''}">${ic(i)} ${l}</button>`).join('')}</div>${tab === 'books' || tab === 'maps' ? '' : `<div class="fchips">${[['', 'All']].concat(SUBJ.map(x => [x, SHORT[x]])).map(([k, l]) => `<button class="${k ? 's-' + k : ''}" aria-pressed="${k === s}" data-go="#/library/${tab}${k ? '/' + k : ''}">${esc(l)}</button>`).join('')}</div>`}</div><div id="libBody" data-t="${tab}" data-s="${s}">${libBody(tab, s, libUI.q)}</div>`;
}
/* full forms */
function abbrFor(id) {
  const D = window.ABBREVS || {}, a = A[id], t = T(id), s = subjOf(id), sp = (window.ABBREV_S || {})[s] || {}, on = window.ABBREV_ONLY || {}; if (!a) return [];
  const blob = [t.name, JSON.stringify([a.defs, a.sections, (FMK.xtra || {})[id] || ''])].join(' '), out = [];
  Object.entries(D).forEach(([k, v]) => { if (k.length < 2 || sp[k] === '' || (on[k] && !on[k].includes(id))) return; if (new RegExp('(^|[^A-Za-z0-9])' + k.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '(?![A-Za-z0-9])').test(blob)) out.push([k, sp[k] || v]); });
  return out.sort((x, y) => x[0].localeCompare(y[0]));
}
const abbrHtml = L => `<dl class="abbr">${L.map(([k, v]) => `<div><dt>${esc(k)}</dt><dd>${esc(v)}</dd></div>`).join('')}</dl>`;
function abbrBody(q) { q = (q || '').trim().toLowerCase(); const L = Object.entries(window.ABBREVS || {}).filter(e => !q || (e[0] + ' ' + e[1]).toLowerCase().includes(q)).sort((a, b) => a[0].localeCompare(b[0], 'en', { sensitivity: 'base' })); return L.length ? abbrHtml(L) : '<p class="muted">No short form matches.</p>'; }
function vAbbr() { return `<div class="libh"><label class="searchpill in">${ic('search')}<input type="search" id="abq" placeholder="Search ${Object.keys(window.ABBREVS || {}).length} full forms, e.g. AMTSL" aria-label="Search full forms"></label></div><section class="blk" id="abBody">${abbrBody('')}</section>`; }

/* ------------------------------------------------------------------ TOPIC PAGE (v11) */
const topicOrder = s => C.subjects[s].units.filter(u => u.name !== 'Unclassified').flatMap(u => u.topics);
const mapsFor = id => (window.MAPS || []).filter(m => m.tids.includes(id));
const mapCard = id => { const L = mapsFor(id); return L.length ? `<div class="ph-card"><div class="ph-k">One-page spider map</div>${L.map(m => `<a class="mapc" href="${esc(m.file)}" data-title="${esc(m.title)}"><img src="${esc(m.file)}" alt="${esc(m.title + ': ' + m.cap)}" loading="lazy"><span>${esc(m.cap)}. Tap to enlarge.</span></a>`).join('')}</div>` : ''; };
const hasInlineDg = a => /"t":"svg"/.test(JSON.stringify(a.sections));
function conceptCard(id) { // a simple tree every student can copy when no special diagram exists
  const a = A[id]; const br = a.sections.slice(0, 8).map(s => { let k = s.subs.filter(b => b.h).map(b => b.h); if (k.length < 2) k = ptsOf(s, 3).map(x => short1(x, 46)); return { name: s.h, kids: k.slice(0, 4) }; });
  return `<div class="ph-card"><div class="ph-k">Draw this as a tree diagram</div>${diagTree({ root: shortName(T(id).name), branches: br })}</div>`;
}
const pdfPage = id => { const s = subjOf(id), m = (window.PDFMAP || {})[s], b = PDFS.find(p => p.k === s); return m && m[id] && b ? { f: b.f, t: b.t, n: m[id] } : null; };
function papersFor(id) { // year papers that asked this topic, newest first
  const s = subjOf(id), seen = {}, out = []; Object.values(T(id).q || {}).forEach(qs => (qs || []).forEach(q => (q.s || []).forEach(x => { if (seen[x]) return; seen[x] = 1; const h = paperHref(s, x); if (h) out.push([x, h, +((x.match(/(?:19|20)\d\d/) || [0])[0]), /DRMGR/.test(x)]); })));
  return out.sort((a, b) => b[2] - a[2] || (b[3] ? 1 : 0) - (a[3] ? 1 : 0));
}
function linkedCard(id) {
  const s = subjOf(id), t = T(id), ch = chapterList(id), un = ((C.books || {})[t.unit] || []).filter(b => !ch.some(c => c[0] === b[2])), pg = pdfPage(id), bk = (window.BOOKS || {}).t && BOOKS.t[id], pp = papersFor(id), mq = MB.filter(x => x.t === id).length, dg = dgKeys(id).length + mapsFor(id).length, ord = topicOrder(s), i = ord.indexOf(id), pv = ord[i - 1], nx = ord[i + 1];
  let h = `<section class="blk linked"><div class="blk-h"><h2>Linked to this topic</h2></div>`;
  h += `<div class="lk4"><a href="#/topic/${id}/pyq"><b>${t.n}</b><span>times asked</span></a><a href="#/topic/${id}/quiz"><b>${mq + ((A[id] || {}).mcq || []).length}</b><span>MCQs</span></a><a href="#/flash/t:${id}"><b>${((A[id] || {}).recall || []).length}</b><span>flashcards</span></a><a href="#/topic/${id}/outline"><b>${dg || 1}</b><span>${dg > 1 ? 'diagrams' : dg ? 'diagram' : 'mind map'}</span></a></div>`;
  if (pp.length) h += `<h3>Papers that asked it</h3><div class="ppch">${pp.slice(0, 10).map(x => `<a class="srcl ${x[3] ? 'dr' : ''}" href="${x[1]}">${esc(x[0])}</a>`).join('')}${pp.length > 10 ? `<a class="srcl" href="#/topic/${id}/pyq">${pp.length - 10} more</a>` : ''}</div>`;
  h += `<h3>Read it in a book</h3>`;
  if (pg) h += lrow({ t: 'Answer book, page ' + pg.n, d: pg.t.replace(/ – .*/, '') + ', works offline once opened', href: `${pg.f}#page=${pg.n}`, icon: 'book', vt: pg.t });
  h += ch.map(c => lrow({ t: chT(c), d: c[1].replace(' · ', ', '), href: driveUrl(c[0]), icon: 'library', vt: c[1].replace(' · ', ', ') + ', ' + chT(c) })).join('');
  if (un.length) h += `<details class="more"><summary>${un.length} more book${un.length > 1 ? 's' : ''} for this unit</summary>${un.map(b => lrow({ t: b[1].replace(' · ', ' '), d: b[0], href: driveUrl(b[2]), icon: 'library', vt: b[0] + ', ' + b[1] })).join('')}</details>`;
  if (bk) h += lrow({ t: 'Google Doc to print or edit', d: bk[0].replace(/ (\d+)$/, ' answer book $1'), href: docUrl(bk[1]), vt: bk[0].replace(/ (\d+)$/, ' answer book $1') });
  h += `</section>`;
  if (pv || nx) h += `<nav class="pn" aria-label="Topics">${pv ? `<a href="#/topic/${pv}/ans"><span>Previous</span><b>${esc(shortName(T(pv).name))}</b></a>` : '<span></span>'}${nx ? `<a class="n" href="#/topic/${nx}/ans"><span>Next</span><b>${esc(shortName(T(nx).name))}</b></a>` : ''}</nav>`;
  return h;
}
function openToc(id) {
  const a = A[id]; if (!a) return; const m = document.createElement('div'); m.className = 'sheet'; m.setAttribute('role', 'dialog'); m.setAttribute('aria-modal', 'true'); m.setAttribute('aria-label', 'Headings');
  m.innerHTML = `<div class="sh-box"><div class="sh-top"><b>Headings in this answer</b><button class="iconbtn sm" data-act="closemodal" aria-label="Close">${ic('close')}</button></div><div class="sh-body"><ol class="toc">${a.sections.map((s, i) => `<li><button data-act="toc-go" data-i="${i}">${esc(s.h)}</button></li>`).join('')}${FMK.xtra[id] ? '<li><button data-act="toc-go" data-i="xtra">Extra textbook points</button></li>' : ''}</ol><div class="row"><button class="btn sm" data-act="toc-all" data-o="0">Close all sections</button><button class="btn sm" data-act="toc-all" data-o="1">Open all sections</button></div></div></div>`;
  document.body.appendChild(m);
}
const BRANDMARK = '<svg viewBox="0 0 32 32" aria-hidden="true"><path d="M7 25 25 7" stroke="#fff" stroke-width="2.4" stroke-linecap="round" opacity=".55"/><path d="M7 20l5 5M12 20l-5 5M13.500 13l5 5M18.500 13l-5 5M20 6l5 5M25 6l-5 5" stroke="#FFD84D" stroke-width="3" stroke-linecap="round"/></svg>';


/* ---------- PDF answer books (rendered to PDF from #/print/<kind>) */
const SITE = 'https://notmymeritbutbygracedevolpers.github.io/vii-sem-prep/';
const appUrl = h => SITE + h;
function printSubject(kind) {
  const S0 = C.subjects[kind], us = S0.units.filter(u => u.name !== 'Unclassified'), ord = topicOrder(kind), mp = (window.PDFMAP || {})[kind] || {}, no = id => ord.indexOf(id) + 1, ex = examList().filter(e => e.s === kind), docs = {}; ord.forEach(id => { const b = ((window.BOOKS || {}).t || {})[id]; if (b) docs[b[0]] = b[1]; });
  let h = `<section class="pt-cover s-${kind}"><p class="pt-logo">VII Sem Prep</p><h1>${esc(S0.name)}</h1><p class="pt-sub">Answer book. ${ord.length} topics with past questions, quick revision, diagrams and full answers.</p><table class="pt-ct"><tr><th>Exam</th><th>Date</th><th>Time</th></tr>${ex.map(e => `<tr><td>${e.kind === 'model' ? 'Model exam' : 'University exam'}</td><td>${esc(fmt(e.date, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' }))}</td><td>${e.kind === 'model' ? '1 to 3 PM' : '10 AM'}</td></tr>`).join('')}</table>
    <h3>How much to write</h3><table class="pt-ct"><tr><th>Marks</th><th>Length</th><th>What to include</th></tr><tr><td>15</td><td>6 to 7 pages</td><td>Definition, introduction, 5 to 7 headings, one labelled diagram or table, conclusion</td></tr><tr><td>5</td><td>1 to 1½ pages</td><td>Definition, 4 or 5 headings with 2 or 3 points each, a small diagram or table</td></tr><tr><td>2</td><td>Half a page</td><td>Definition and 3 or 4 points</td></tr></table>
    <h3>Links</h3><p class="pt-links"><a href="${appUrl('#/syllabus/' + kind)}">All answers in the app</a><a href="${appUrl('#/pyq/' + kind + '/ESSAY')}">Past questions</a><a href="${appUrl('#/mcq/' + kind)}">MCQ practice</a><a href="${appUrl('#/predict/' + kind)}">Predicted paper</a><a href="${appUrl('#/library/chapters/' + kind)}">Textbook chapters</a>${Object.entries(docs).map(([l, id]) => `<a href="${docUrl(id)}">Google Doc: ${esc(l)}</a>`).join('')}</p>
    <p class="pt-made">Made ${esc(new Date().toLocaleDateString('en-IN', { day: 'numeric', month: 'long', year: 'numeric' }))} from ${S0.papers} past papers. ${SITE.replace('https://', '')}</p></section>`;
  h += `<section class="pt-toc"><h2 id="contents">Contents</h2>${us.map(u => `<div class="pt-tu"><h3>${esc(u.name)}</h3>${u.topics.map(id => `<a href="#t-${id}"><span>${no(id)}</span><b>${esc(T(id).name)}</b><em>${TIER[id] === 'vh' ? 'Very high' : TIER[id] === 'h' ? 'High' : ''}</em><i>${mp[id] || ''}</i></a>`).join('')}</div>`).join('')}${kind === 'CHN' ? `<div class="pt-tu"><a href="#facts"><span></span><b>CHN quick facts</b><em></em><i>${mp.facts || ''}</i></a></div>` : ''}</section>`;
  us.forEach(u => { h += `<h1 class="pt-unit s-${kind}">${esc(u.name)}</h1>` + u.topics.map(id => printTopic(id, no(id))).join(''); });
  if (kind === 'CHN' && window.CHNFACTS) h += `<h1 class="pt-unit s-CHN" id="facts">CHN quick facts</h1>` + factsBody('', 'all');
  return `<div class="print-doc">${h}</div>`;
}

/* ------------------------------------------------------------------ LEARN, PYQ, PAPERS, PRACTISE (v11) */
let curSub = ''; // the subject the student looked at last; otherwise the next exam's subject
const defSub = s => { if (C.subjects[s]) { curSub = s; return s; } return curSub || (nextExam() || {}).s || 'CHN'; };
const priTag = id => TIER[id] === 'vh' ? '<span class="pr vh">Very high</span>' : TIER[id] === 'h' ? '<span class="pr h">High</span>' : '';
function topicRow(id) {
  const t = T(id), st = tstatus(id); if (!t) return '';
  return `<div class="tr s-${subjOf(id)} ${st}"><button class="tick" data-act="learn" data-id="${id}" aria-pressed="${!!st}" aria-label="${st ? 'Unmark' : 'Mark'} ${esc(shortName(t.name))} as learned">${ic('check')}</button><a href="#/topic/${id}"><b>${esc(t.name)}</b><span>${t.n ? `Asked ${t.n}×${t.dr ? `, DRMGR ${t.dr}×` : ''}` : 'Not asked yet'}${priTag(id)}</span></a></div>`;
}
const synUI = { f: 'all' };
const paperLbl = p => [p.m, p.y].filter(Boolean).join(' ') + ' ' + ({ 'DRMGR-ERI': 'DRMGR-ERI', TNMGRMU: 'TN Dr MGR' }[p.u] || p.u) + (p.t && p.t !== 'University' ? ' ' + p.t.toLowerCase() : '');


  /* ------------------------------------------------------------------ ROUTER */
  let lastRoute = '';
  const midX = el => { const p = el.parentElement; p.scrollLeft = el.offsetLeft - p.offsetLeft - (p.clientWidth - el.offsetWidth) / 2; };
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
      case 'library': html = vLibrary(p[1], p[2]); tab = 'library'; break;
      case 'abbr': html = vAbbr(); tab = 'syllabus'; break;
      case 'syllabus': html = vSyllabus(p[1]); tab = 'syllabus'; break;
      case 'pyq': html = vPyq(p[1], p[2]); tab = 'pyq'; break;
      case 'sprint': html = vSprint(); tab = 'home'; break;
      case 'mocks': html = vMocks(); tab = 'practice'; break;
      case 'mock': html = vMock(p[1], p[2]); tab = 'practice'; break;
      case 'archive': html = vArchive(p[1], p[2]); tab = 'pyq'; break;
      case 'predict': html = vPredict(p[1], p[2]); tab = 'pyq'; break;
      case 'practice': html = vPractice(); tab = 'practice'; break;
      case 'mcq': html = vMcq(p[1], p[2], p[3]); tab = 'practice'; break;
      case 'papers': html = vPapers(); tab = 'practice'; break;
      case 'paper': html = vPaper(p[1]); tab = 'practice'; break;
      case 'focus': html = vFocus(); tab = 'home'; break;
      case 'inc': html = vInc(p[1]); tab = 'syllabus'; break;
      case 'glossary': html = vGlossary(params.get('q')); tab = 'syllabus'; break;
      case 'diagrams': html = vDiagrams(); tab = 'syllabus'; break;
      case 'facts': html = vFacts(params.get('q'), p[1]); tab = 'syllabus'; break;
      case 'profile': html = vProfile(); tab = 'home'; break;
      case 'downloads': html = vLibrary('books'); tab = 'library'; break;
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
    const yc = document.querySelector('.ychip[aria-selected=true]'); if (yc && raw !== lastRoute) midX(yc);
    document.querySelectorAll('.seg [aria-selected=true],.tabs7 [aria-selected=true]').forEach(b => { if (raw !== lastRoute) midX(b); });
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
    if (e.target.classList && (e.target.classList.contains('modal') || e.target.classList.contains('sheet'))) { if (!e.target.querySelector('#welcomeForm')) e.target.remove(); return; }
    if (!e.target.closest('[data-act],a,button,.dgv')) { const fg = e.target.closest('figure.dgm'); if (fg && fg.closest('main,.modal')) { openDiagram(fg); return; } }
    const b = e.target.closest('[data-act]'); if (!b) return;
    const a = b.dataset.act, id = b.dataset.id;
    switch (a) {
      case 'open-q-ans': openQuestionAnswer(b.dataset.tid, b.dataset.q, b.dataset.cat, b.dataset.src); return;
      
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
      case 'tier': pyqUI.tier = b.dataset.v; pyqUI.lim = 25; break;
      case 'pyqhide': pyqUI.hide = !pyqUI.hide; break;
      case 'pyqmore': pyqUI.lim = (pyqUI.lim || 25) + 50; break;
      case 'synf': synUI.f = b.dataset.v; break;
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
      case 'closemodal': { const l = b.closest('.modal,.dgv,.sheet'); if (l) l.remove(); return; }
      case 'tools': openTools(); return;
      case 'toc': openToc(id); return;
      case 'toc-go': { const go = () => { const el = document.getElementById(b.dataset.i === 'xtra' ? 'xtra' : 'sec-' + b.dataset.i); if (!el) return; if (el.tagName === 'DETAILS') el.open = true; window.scrollTo({ top: el.getBoundingClientRect().top + window.scrollY - 118, behavior: matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' }); }; const sh = b.closest('.sheet'); if (sh) { sh.remove(); setTimeout(go, 60); } else go(); return; }
      case 'toc-all': document.querySelectorAll('main details.ans-sec').forEach(d => { d.open = b.dataset.o === '1'; }); { const sh = b.closest('.sheet'); if (sh) sh.remove(); } return;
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
  document.addEventListener('keydown', e => { if ((e.key === 'Enter' || e.key === ' ') && e.target.matches && e.target.matches('.term')) { e.preventDefault(); e.target.click(); return; } if ((e.key === 'Enter' || e.key === ' ') && e.target.matches('[data-act=flip]')) { e.preventDefault(); flashState.flip = !flashState.flip; rerender(); } if (e.key === 'Escape') { const l = layers().pop(); if (l && !l.querySelector('#welcomeForm')) l.remove(); } });
  document.addEventListener('change', e => {
    const el = e.target;
    if (el.dataset.key) {
      if (el.checked) { S.checks[el.dataset.key] = 1; if (el.dataset.xp) award('C:' + el.dataset.key, Number(el.dataset.xp), true); } else { delete S.checks[el.dataset.key]; unaward('C:' + el.dataset.key); }
      save(); const date = el.dataset.key.startsWith('tq:') ? (location.hash.match(/level\/(\d{4}-\d\d-\d\d)/) || [])[1] : el.dataset.key.split(':')[1]; const d = date && C.plan[levelIdx(date)]; rerender(); if (d) checkLevelComplete(d); return;
    }
    if (el.dataset.mockscore) { const m = S.mocks[el.dataset.mockscore] = S.mocks[el.dataset.mockscore] || {}; m.score = el.value; save(); toast('Score saved'); return; }
    if (el.id === 'paperPick') { location.hash = '#/archive/' + el.dataset.s + '/' + el.value; return; }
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
    if (el.id === 'libq') { clearTimeout(inT); inT = setTimeout(() => { libUI.q = el.value; const b = document.getElementById('libBody'); if (b) b.innerHTML = libBody(b.dataset.t, b.dataset.s, el.value); }, 160); }
    if (el.id === 'abq') { clearTimeout(inT); inT = setTimeout(() => { const b = document.getElementById('abBody'); if (b) b.innerHTML = abbrBody(el.value); }, 120); }
    if (el.id === 'factq') { clearTimeout(inT); inT = setTimeout(() => { const fb = document.getElementById('factBody'); if (fb) fb.innerHTML = factsBody(el.value, fb.dataset.g); }, 200); }
    if (el.id === 'glsearch') { clearTimeout(inT); inT = setTimeout(() => { history.replaceState(null, '', '#/glossary?q=' + encodeURIComponent(el.value)); document.getElementById('glResults').innerHTML = glossResults(el.value); }, 200); }
    if (el.dataset.note) { clearTimeout(inT); inT = setTimeout(() => { S.notes[el.dataset.note] = el.value; save(); }, 400); }
    if (el.id === 'pyqSearch') { pyqUI.q = el.value; pyqUI.lim = 25; const p = location.hash.split('/'); const s = C.subjects[p[2]] ? p[2] : defSub(''), c = p[3] || 'ESSAY'; document.getElementById('pyqResults').innerHTML = pyqResults(pyqItems()[s][CATS.some(x => x[0] === c) ? c : 'ESSAY'], c); }
    if (el.id === 'gsearch') { clearTimeout(inT); inT = setTimeout(() => { history.replaceState(null, '', '#/search?q=' + encodeURIComponent(el.value)); document.getElementById('searchResults').innerHTML = searchResults(el.value); }, 250); }
  });
  if (window.matchMedia) { const mq = matchMedia('(prefers-color-scheme: dark)'); if (mq.addEventListener) mq.addEventListener('change', applyTheme); }
  function jumpSec() { const p = location.hash.replace(/^#\/?/, '').split('/'); if (p[0] !== 'topic' || p[3] == null) return false; const el = document.getElementById('sec-' + p[3]); if (!el) return false; if (el.tagName === 'DETAILS') el.open = true; const y = el.getBoundingClientRect().top + window.scrollY - 118; window.scrollTo({ top: y, behavior: 'instant' }); el.classList.add('flash'); return true; }
  window.addEventListener('hashchange', () => { route(); if (!jumpSec()) window.scrollTo({ top: 0, behavior: 'instant' }); main.focus({ preventScroll: true }); });
  window.__closeActiveModal = closeTop;
  applyTheme(); route(); setTimeout(jumpSec, 50);
  (() => { // cloud sync link shared by the class rep: ?sync=https://script.google.com/...
    try { const q = new URLSearchParams(location.search), su = q.get('sync'); if (su && /^https:\/\/script\.google\.com\//.test(su)) { sset('vii-sync-url', su); history.replaceState(null, '', location.pathname + location.hash); setTimeout(() => toast('Cloud sync link added'), 800); } } catch (e) { }
    if (!curProf()) setTimeout(() => { if (!location.hash.startsWith('#/print')) welcomeModal(); }, 600);
    else setTimeout(() => pullRemote(true), 1500);
  })();
  if ('serviceWorker' in navigator && /^https?:$/.test(location.protocol)) navigator.serviceWorker.register('sw.js').catch(() => { });
})();
